import hashlib
import io
import json
import os
import subprocess
import sys
import unittest
from contextlib import redirect_stderr, redirect_stdout
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest.mock import patch
from zipfile import ZipFile

from scripts.production import common, releases
from scripts.production.check_production import check_sample
from scripts.production.fabric import prepare_fabric
from scripts.production.forge import (
    install,
    prepare_forge_client,
    prepare_forge_server,
    seed_server_libraries,
    service_classpath,
)
from scripts.production.prepare import main


class ProductionClientTest(unittest.TestCase):
    def test_forge_only_releases_reject_fabric_before_creating_a_launch(self):
        for version in ("1.10.2", "1.11.2", "1.12.2", "1.13.2"):
            with (
                self.subTest(version=version),
                patch.object(sys, "argv", ["prepare", "--minecraft", version, "--loader", "fabric"]),
                redirect_stderr(io.StringIO()) as error, self.assertRaises(SystemExit),
            ):
                main()
            self.assertIn(f"Unsupported loader fabric for Minecraft {version}", error.getvalue())

    def test_launchwrapper_requires_game_translated_greeting_in_addition_to_mixin_and_at(self):
        for mc in ("1.10.2", "1.11.2", "1.12.2"):
            with self.subTest(mc=mc), TemporaryDirectory() as folder:
                log = Path(folder, "client-gradle.log")
                markers = ("hello_multiver ResourceLocation Mixin applied\n"
                           "hello_multiver Forge AT applied: hello_multiver:example\n")
                log.write_text(markers, encoding="utf-8")
                with self.assertRaisesRegex(ValueError, "lang applied"):
                    check_sample(Path(folder), "forge", mc)
                log.write_text(markers + f"hello_multiver lang applied: Hello from Minecraft {mc}!\n", encoding="utf-8")
                check_sample(Path(folder), "forge", mc)

    def test_launchwrapper_installs_embedded_universal_and_isolates_mixin_on_both_sides(self):
        for release, version in ((releases.MC_1_10_2, "1.10.2-12.18.3.2511"),
                                 (releases.MC_1_11_2, "1.11.2-13.20.1.2588")):
            with self.subTest(mc=release.minecraft):
                self.check_embedded_universal(release, version)

    def check_embedded_universal(self, release, version):
        with (
            TemporaryDirectory() as folder, patch.object(releases, "REPO", Path(folder)),
            patch.object(releases, "MULTIVER", Path(folder)), patch.dict(releases.VERSIONS),
            patch.object(common, "assets_root", return_value=Path(folder)), redirect_stdout(io.StringIO()),
        ):
            mc = release.minecraft
            root = release.root("forge")
            root.mkdir(parents=True)
            libs = Path(folder, "packages/forge-launchwrapper-1.12-mixin/build/libs")
            libs.mkdir(parents=True)
            dependencies = ("mixin-0.8.5.jar", "asm-debug-all-5.2.jar", "guava-21.0.jar")
            for name in ("forge-launchwrapper-1.12-launcher.jar", "forge-launchwrapper-1.12-engine.jar", *dependencies):
                (libs / name).write_bytes(name.encode())
                releases.VERSIONS[f"{mc}.sha256." + name] = hashlib.sha256(name.encode()).hexdigest()
            module = f"net.minecraftforge:forge:{version}"
            universal = f"forge-{version}-universal.jar"
            profile = json.dumps({
                "install": {"path": module, "filePath": universal},
                "versionInfo": {
                    "id": f"{mc}-forge{version}", "mainClass": "net.minecraft.launchwrapper.Launch",
                    "minecraftArguments": "--tweakClass net.minecraftforge.fml.common.launcher.FMLTweaker --versionType Forge",
                    "libraries": [{"name": module}, {"name": "jline:jline:2.13", "clientreq": False,
                                   "serverreq": True, "checksums": [hashlib.sha1(b"jline").hexdigest()]}],
                },
            }).encode()
            installer = root / f"forge-{version}-installer.jar"
            with ZipFile(installer, "w") as archive:
                archive.writestr("install_profile.json", profile)
                archive.writestr(universal, b"forge")
            release = release._replace(installer_sha256=hashlib.sha256(installer.read_bytes()).hexdigest(),
                                       profile_sha1=hashlib.sha1(profile).hexdigest())
            downloads = {s: {"url": s, "sha1": hashlib.sha1(s.encode()).hexdigest()} for s in ("client", "server")}
            manifest = {"downloads": downloads, "assetIndex": {"id": mc.rsplit(".", 1)[0]}, "libraries": []}
            responses = {"client": b"client", "server": b"server",
                         "https://libraries.minecraft.net/jline/jline/2.13/jline-2.13.jar": b"jline"}
            with (patch("scripts.production.forge.game_manifest", return_value=manifest),
                  patch("scripts.production.forge_launchwrapper.LOG_CONFIG_SHA1", hashlib.sha1(b"xml").hexdigest()),
                  patch("urllib.request.urlopen", side_effect=lambda url, timeout: io.BytesIO(
                      b"xml" if str(url).endswith(".xml") else responses[getattr(url, "full_url", url)]))):
                for side, prepare, game in (("client", prepare_forge_client, f"{mc}.jar"),
                                            ("server", prepare_forge_server, f"minecraft_server.{mc}.jar")):
                    prepare(Path("java"), "linux", release)
                    args = [json.loads(line) for line in (root / f"{side}.args").read_text(encoding="utf-8").splitlines()]
                    self.assertIn("-Dmcmultiver.side=" + side.upper(), args)
                    self.assertEqual(args[-2:], ["--tweakClass",
                                                 "io.github.yuu1111.mcmultiver.launchwrapper.v1_12.launcher.ForgeMixinTweaker"])
                    cp = args[args.index("-cp") + 1].split(os.pathsep)
                    self.assertEqual([Path(path).name for path in cp], [universal, "forge-launchwrapper-1.12-launcher.jar", game])
                    self.assertEqual(Path(cp[0]).read_bytes(), b"forge")
                jline = root / "server/libraries/jline/jline/2.13/jline-2.13.jar"
                jline.write_bytes(b"invalid")
                with self.assertRaisesRegex(ValueError, "Hash mismatch: .*jline"):
                    prepare_forge_server(Path("java"), "linux", release)
                for name in dependencies:
                    with self.subTest(name=name), self.assertRaisesRegex(ValueError, "Hash mismatch: .*" + name):
                        (libs / name).write_bytes(b"invalid")
                        prepare_forge_client(Path("java"), "linux", release)
                    (libs / name).write_bytes(name.encode())

    def test_forge14_launchwrapper_verifies_unpatched_jars_and_extracts_classifier_only_natives(self):
        def artifact(path):
            return {"path": path.name, "url": "", "sha1": hashlib.sha1(path.read_bytes()).hexdigest()}

        def arguments(side):
            return [json.loads(line) for line in (root / f"{side}.args").read_text(encoding="utf-8").splitlines()]

        with (
            TemporaryDirectory() as folder, patch.object(releases, "REPO", Path(folder)),
            patch.object(common, "assets_root", return_value=Path(folder)), redirect_stdout(io.StringIO()),
            patch.dict(releases.VERSIONS, {"1.12.2.sha256.mixin-0.8.5.jar": hashlib.sha256(b"mixin").hexdigest()}),
        ):
            release = releases.MC_1_12_2
            root = release.root("forge")
            libs = root / "client/libraries"
            libs.mkdir(parents=True)
            mixin = release.forge_build_directory / "forgegradle/libraries/mixin-0.8.5.jar"
            mixin.parent.mkdir(parents=True)
            mixin.write_bytes(b"mixin")
            forge = libs / f"forge-{release.forge_version}.jar"
            forge.write_bytes(b"forge")
            server = root / "server/minecraft_server.1.12.2.jar"
            server.parent.mkdir()
            server.write_bytes(b"server")
            (server.parent / forge.name).write_bytes(forge.read_bytes())
            client = root / "client/versions/1.12.2/1.12.2.jar"
            client.parent.mkdir(parents=True)
            client.write_bytes(b"client")
            native = libs / "natives-linux.jar"
            with ZipFile(native, "w") as archive:
                archive.writestr("liblwjgl64.so", b"native")
                archive.writestr("../invalid.so", b"invalid")
            manifest = {"downloads": {"server": artifact(server), "client": artifact(client)}, "assetIndex": {"id": "1.12"},
                        "libraries": [{"name": "example:platform:1", "natives": {"linux": "natives-linux"},
                                       "downloads": {"classifiers": {"natives-linux": artifact(native)}}}]}
            profile = root / "client/versions" / release.forge_profile / (release.forge_profile + ".json")
            profile.parent.mkdir()
            profile.write_text(json.dumps({
                "mainClass": "net.minecraft.launchwrapper.Launch",
                "minecraftArguments": "--tweakClass net.minecraftforge.fml.common.launcher.FMLTweaker --versionType Forge",
                "libraries": [{"name": ":".join(release.module), "downloads": {"artifact": artifact(forge)}}],
            }), encoding="utf-8")
            installer = root / f"forge-{release.forge_version}-installer.jar"
            with ZipFile(installer, "w") as archive:
                archive.writestr("version.json", profile.read_bytes())
                archive.writestr("install_profile.json", json.dumps({"libraries": [], "processors": []}))
            release = release._replace(installer_sha256=hashlib.sha256(installer.read_bytes()).hexdigest(),
                                       profile_sha1=artifact(profile)["sha1"])
            with patch("scripts.production.forge.game_manifest", return_value=manifest):
                prepare_forge_client(Path("java"), "linux", release)
                prepare_forge_server(Path("java"), "linux", release)
                args = arguments("client")
                self.assertEqual(args[-4:], ["--tweakClass", "net.minecraftforge.fml.common.launcher.FMLTweaker",
                                              "--tweakClass", "org.spongepowered.asm.launch.MixinTweaker"])
                self.assertEqual(args[args.index("-cp") + 1].split(os.pathsep),
                                 [p.as_posix() for p in (forge, mixin, client)])
                natives, = [Path(arg.split("=", 1)[1]) for arg in args if arg.startswith("-Djava.library.path=")]
                self.assertEqual((natives / "liblwjgl64.so").read_bytes(), b"native")
                self.assertFalse((natives.parent / "invalid.so").exists())
                self.assertEqual(arguments("server")[-3:], ["net.minecraftforge.fml.relauncher.ServerLaunchWrapper",
                                                             "--tweakClass", "org.spongepowered.asm.launch.MixinTweaker"])
                server.write_bytes(b"bad")
                with self.assertRaisesRegex(ValueError, "Hash mismatch"):
                    prepare_forge_server(Path("java"), "linux", release)
                native.write_bytes(b"bad")
                with self.assertRaisesRegex(ValueError, "Hash mismatch"):
                    prepare_forge_client(Path("java"), "linux", release)

    def test_modlauncher_2_1_5_isolates_verified_mixin(self):
        with TemporaryDirectory() as folder, patch.object(releases, "MULTIVER", Path(folder)):
            libs = Path(folder, "packages/forge-modlauncher-2.1.5-mixin/build/libs")
            libs.mkdir(parents=True)
            launcher, engine, mixin = "forge-modlauncher-2.1.5-launcher.jar", "forge-modlauncher-2.1.5-engine.jar", "mixin-0.8.5.jar"
            asm = ["asm-util-6.2.jar", "asm-analysis-6.2.jar"]
            for jar in (launcher, engine, mixin, *asm):
                (libs / jar).write_bytes(jar.encode())
            hashes = {"1.13.2.sha256." + name: hashlib.sha256(name.encode()).hexdigest() for name in (mixin, *asm)}
            with patch.dict(releases.VERSIONS, hashes):
                self.assertCountEqual([Path(p).name for p in service_classpath(releases.MC_1_13_2)], [launcher, *asm])
                (libs / mixin).write_bytes(b"invalid")
                with self.assertRaisesRegex(ValueError, "Hash mismatch"):
                    service_classpath(releases.MC_1_13_2)

    def test_assets_download_without_launcher_and_detect_stale_cache(self):
        sound = b"sound"
        key = hashlib.sha1(sound).hexdigest()
        data = json.dumps({"objects": {"sound.ogg": {"hash": key}}}).encode()
        index = {"id": "1.16", "url": "https://example.org/index", "sha1": hashlib.sha1(data).hexdigest()}
        body = {index["url"]: data, f"https://resources.download.minecraft.net/{key[:2]}/{key}": sound}
        with (
            TemporaryDirectory() as folder,
            patch.dict(os.environ, APPDATA=folder),
            patch("urllib.request.urlopen", side_effect=lambda url, **_: io.BytesIO(body[url])),
        ):
            cache = Path(folder, "assets")
            assets = common.mojang_assets(index, cache)
            obj = assets / "objects" / key[:2] / key
            self.assertEqual(obj.read_bytes(), sound)
            obj.write_bytes(b"bad")
            with self.assertRaisesRegex(ValueError, "Hash mismatch"):
                common.mojang_assets(index, cache)

    def test_verified_fabric_launch_is_isolated_and_rejects_modified_api(self):
        profile = {
            "id": "fabric-client",
            "mainClass": "net.fabricmc.loader.impl.launch.knot.KnotClient",
            "arguments": {"jvm": ["-Dexample= value "], "game": []},
            "libraries": [{"name": "net.fabricmc:fabric-loader:1", "url": "https://loader/"}],
        }
        jar = b"client"
        artifact = {"url": "https://game/client", "sha1": hashlib.sha1(jar).hexdigest()}
        lwjgl = {"path": "lwjgl.jar", "url": "https://game/lwjgl", "sha1": hashlib.sha1(b"lwjgl").hexdigest()}
        native = {"path": "natives-windows.jar", "url": "https://game/windows",
                  "sha1": hashlib.sha1(b"windows").hexdigest()}
        manifest = json.dumps({
            "downloads": {"client": artifact},
            "assetIndex": {"id": "42"},
            "libraries": [
                {"name": "linux", "rules": [{"action": "allow", "os": {"name": "linux"}}]},
                {"name": "org.lwjgl:lwjgl:3.2.2", "downloads": {"artifact": lwjgl}},
                {"name": "org.lwjgl:lwjgl:3.2.2", "natives": {"windows": "natives-windows", "linux": "natives-linux"},
                 "downloads": {"artifact": lwjgl, "classifiers": {"natives-windows": native}}},
            ],
        }).encode()
        canonical = json.dumps(profile, sort_keys=True, separators=(",", ":")).encode()

        def download(url, **kwargs):
            if url.endswith("/profile/json"):
                return io.BytesIO(json.dumps(dict(profile, time="now", releaseTime="then")).encode())
            if url.startswith("https://piston-meta.mojang.com/"):
                return io.BytesIO(manifest)
            if url.startswith(releases.FABRIC_MAVEN + "net/fabricmc/fabric-api/"):
                return io.BytesIO(b"api")
            return io.BytesIO({"https://game/client": jar,
                               "https://game/lwjgl": b"lwjgl",
                               "https://game/windows": b"windows",
                               "https://loader/net/fabricmc/fabric-loader/1/fabric-loader-1.jar": b"loader"}[url])

        with TemporaryDirectory() as folder:
            root = Path(folder) / "Fabric client"
            with (
                patch.object(releases.Release, "root", return_value=root),
                patch.multiple(releases, FABRIC_LOADER_SHA256=hashlib.sha256(b"loader").hexdigest(),
                               CURRENT=releases.CURRENT._replace(
                                   base_sha1=hashlib.sha1(manifest).hexdigest(),
                                   fabric_profile_sha256=hashlib.sha256(canonical).hexdigest(),
                                   api_sha256=hashlib.sha256(b"api").hexdigest())),
                patch.object(common, "assets_root", return_value=Path(folder)),
                patch("urllib.request.urlopen", side_effect=download),
                patch.object(sys, "argv", ["prepare", "--loader", "fabric"]),
                patch("platform.system", return_value="Windows"),
                patch("platform.machine", return_value="AMD64"),
                patch("shutil.which", return_value="java"),
                patch("subprocess.run") as java,
                redirect_stdout(io.StringIO()),
            ):
                java.return_value.returncode = 0
                java.return_value.stdout = b'openjdk version "25"'
                main()
                lines = (root / "client.args").read_text(encoding="utf-8").splitlines()
                args = [json.loads(line) for line in lines]
                self.assertIn("-Dexample= value ", args)
                self.assertIn(profile["mainClass"], args)
                classpath = args[args.index("-cp") + 1].split(os.pathsep)
                self.assertEqual([Path(p).read_bytes() for p in classpath], [b"loader", b"lwjgl", b"windows", jar])
                self.assertTrue(all(Path(p).is_relative_to(root) for p in classpath))
                api, = [Path(arg.split("=", 1)[1]) for arg in args if arg.startswith("-Dfabric.addMods=")]
                self.assertEqual(api.read_bytes(), b"api")
                api.write_bytes(b"tampered")
                with self.assertRaisesRegex(ValueError, "Hash mismatch"):
                    main()

    def test_forge_prepares_separate_verified_module_paths_for_each_java_runtime(self):
        for name, mc, java, group, artifact, profile in (
            ("MC_1_21_1", "1.21.1", 21, "net/neoforged", "neoforge", "neoforge-21.1.269"),
            ("MC_1_20_1", "1.20.1", 17, "net/neoforged", "forge", "1.20.1-forge-47.1.106"),
            ("MC_1_19_2", "1.19.2", 17, "net/minecraftforge", "forge", "1.19.2-forge-43.5.0"),
            ("MC_1_18_2", "1.18.2", 17, "net/minecraftforge", "forge", "1.18.2-forge-40.3.12"),
            ("MC_1_17_1", "1.17.1", 16, "net/minecraftforge", "forge", "1.17.1-forge-37.1.1"),
            ("MC_1_16_5", "1.16.5", 8, "net/minecraftforge", "forge", "1.16.5-forge-36.2.34"),
            ("MC_1_15_2", "1.15.2", 8, "net/minecraftforge", "forge", "1.15.2-forge-31.2.57"),
            ("MC_1_14_4", "1.14.4", 8, "net/minecraftforge", "forge", "1.14.4-forge-28.2.26"),
        ):
            with self.subTest(minecraft=mc):
                self.check_forge_client(name, mc, java, group, artifact, profile)

    def check_forge_client(self, name, mc, java_version, group, artifact, profile):
        jar = mc.encode()
        game = {"sha1": hashlib.sha1(jar).hexdigest()}
        vanilla = json.dumps({"assetIndex": {"id": "17"}, "downloads": {"client": game}, "libraries": []}).encode()
        loader = json.dumps({
            "mainClass": "BootstrapLauncher", "libraries": [],
            "arguments": {"game": []} if mc in ("1.14.4", "1.15.2") else {"game": [], "jvm": [
                "-DignoreList=client-extra,${version_name}.jar",
                *(["--add-exports=java.base/sun.security.util=ALL-UNNAMED",
                   "--add-opens=java.base/java.util.jar=ALL-UNNAMED"] if java_version == 8 else [
                    "-p", "${library_directory}/a.jar${classpath_separator}${library_directory}/b.jar",
                ])]},
        }).encode()
        release = getattr(releases, name)._replace(
            base_sha1=hashlib.sha1(vanilla).hexdigest(), profile_sha1=hashlib.sha1(loader).hexdigest())
        with (
            TemporaryDirectory() as folder,
            patch.object(releases, name, release),
            patch.dict(releases.VERSIONS, {
                "1.14.4.forgeServices": "mixin.jar",
                "1.14.4.sha256.mixin.jar": hashlib.sha256(b"service").hexdigest(),
            }),
            patch.object(releases, "REPO", Path(folder)),
            patch.object(common, "assets_root", return_value=Path(folder)),
            patch.object(sys, "argv", ["prepare", "--minecraft", mc]),
            patch("platform.system", return_value="Linux"),
            patch("platform.machine", return_value="x86_64"),
            patch("shutil.which", return_value="java"),
            patch("subprocess.run") as java,
            redirect_stderr(io.StringIO()), redirect_stdout(io.StringIO()),
        ):
            root = Path(folder) / f"artifacts/production-{mc}"
            java.return_value.returncode = 0
            java.return_value.stdout = b'openjdk version "25"'
            with self.assertRaises(SystemExit):
                main()
            self.assertFalse(root.exists())
            java.return_value.stdout = (b'openjdk version "1.8.0_514"' if java_version == 8 else
                                        f'openjdk version "{java_version}.0.2"'.encode())
            versions = root / "client/versions"
            (versions / profile).mkdir(parents=True)
            (versions / profile / (profile + ".json")).write_bytes(loader)
            (versions / mc).mkdir()
            (versions / mc / f"{mc}.json").write_bytes(b"updated installer metadata")
            (versions / mc / f"{mc}.jar").write_bytes(jar)
            libraries = root / "client/libraries"
            mods = libraries / group / artifact / release.forge_version
            mods.mkdir(parents=True)
            neo = f"{artifact}-{release.forge_version}"
            (mods / (neo + "-universal.jar")).touch()
            with patch("urllib.request.urlopen", return_value=io.BytesIO(b"invalid")), self.assertRaisesRegex(ValueError, "Hash mismatch"):
                main()
            with patch("urllib.request.urlopen", return_value=io.BytesIO(vanilla)), self.assertRaisesRegex(ValueError, "Missing installed"):
                main()
            (mods / (neo + "-client.jar")).touch()
            if mc == "1.14.4":
                service = release.forge_build_directory / "forgegradle/libraries/mixin.jar"
                service.parent.mkdir(parents=True)
                service.write_bytes(b"invalid")
                with self.assertRaisesRegex(ValueError, "Hash mismatch"):
                    main()
                service.write_bytes(b"service")
            main()
            args = [json.loads(line) for line in (root / "client.args").read_text(encoding="utf-8").splitlines()]
            if mc == "1.14.4":
                self.assertIn(service.as_posix(), args[args.index("-cp") + 1].split(os.pathsep))
            self.assertEqual(f"-DignoreList=client-extra,{mc}.jar" in args, mc not in ("1.14.4", "1.15.2"))
            self.assertEqual(args[args.index("--version") + 1], profile)
            self.assertEqual("--enable-native-access=ALL-UNNAMED" in args, java_version >= 17)
            self.assertEqual("-Dforge.enableGameTest=true" in args, artifact == "forge" and java_version >= 17)
            if java_version == 8:
                self.assertFalse(any(s.startswith("--add-") for s in args))
            else:
                self.assertEqual(args[args.index("-p") + 1].split(os.pathsep),
                                 [(libraries / name).as_posix() for name in ("a.jar", "b.jar")])


class ProductionServerTest(unittest.TestCase):
    def test_modlauncher_2_1_5_both_sides_require_gradle_processors_before_running_installer(self):
        with (
            TemporaryDirectory() as folder, patch.object(releases, "REPO", Path(folder)),
            patch("subprocess.run", return_value=subprocess.CompletedProcess([], 0)) as installer_run,
        ):
            release = releases.MC_1_13_2
            root = Path(folder)
            processors = release.forge_build_directory / "forgegradle/processors"
            processors.mkdir(parents=True)
            libraries = []
            for tool in ("installertools", "binarypatcher"):
                name = f"{tool}.jar"
                (processors / name).write_bytes(tool.encode())
                artifact = {"path": name, "sha1": hashlib.sha1(tool.encode()).hexdigest()}
                libraries.append({"name": f"net.minecraftforge:{tool}:1", "downloads": {"artifact": artifact}})
            installer = root / f"forge-{release.forge_version}-installer.jar"
            with ZipFile(installer, "w") as archive:
                archive.writestr("install_profile.json", json.dumps({"libraries": libraries}))
                archive.writestr("version.json", json.dumps({"libraries": []}))
            release = release._replace(installer_sha256=hashlib.sha256(installer.read_bytes()).hexdigest())
            for side in ("client", "server"):
                install(Path("java"), release, root, side)
                for tool in ("installertools", "binarypatcher"):
                    self.assertEqual((root / side / f"libraries/{tool}.jar").read_bytes(), tool.encode())
            (processors / "binarypatcher.jar").write_bytes(b"invalid")
            with self.assertRaisesRegex(ValueError, "Hash mismatch"):
                install(Path("java"), release, root)
            self.assertEqual(installer_run.call_count, 2)

    def test_only_pinned_downloads_are_copied_to_forge_server(self):
        with TemporaryDirectory() as folder:
            root = Path(folder)
            client = root / "client/libraries"
            client.mkdir(parents=True)
            installer = root / "installer.jar"
            with ZipFile(installer, "w") as archive:
                for name, jar in (("install_profile.json", "tool.jar"), ("version.json", "runtime.jar")):
                    (client / jar).write_bytes(b"verified")
                    artifact = {"url": "https://example.org/" + jar, "path": jar,
                                "sha1": hashlib.sha1(b"verified").hexdigest()}
                    archive.writestr(name, json.dumps({"libraries": [{"downloads": {"artifact": artifact}}]}))
            (client / "client-only.jar").touch()
            (client / "runtime.jar").write_bytes(b"corrupt")
            with self.assertRaisesRegex(ValueError, "Hash mismatch"):
                seed_server_libraries(installer, root)
            server = root / "server/libraries"
            self.assertFalse((server / "runtime.jar").exists())
            (client / "runtime.jar").write_bytes(b"verified")
            seed_server_libraries(installer, root)
            self.assertEqual({p.name for p in server.iterdir()}, {"tool.jar", "runtime.jar"})
            self.assertFalse((server / "runtime.jar").samefile(client / "runtime.jar"))

    def test_failed_install_reports_both_log_tails_without_retry(self):
        def fail(*args, stdout, stderr, **kwargs):
            stdout.write(b"old line\n" + b"progress\n" * 20 + b"failed download\n")
            stderr.write(b"connection lost\n")
            return subprocess.CompletedProcess(args, 7)

        with (
            TemporaryDirectory() as directory,
            patch("scripts.production.forge.forge_installer", return_value="installer.jar"),
            patch("subprocess.run", side_effect=fail) as run,
            self.assertRaises(RuntimeError) as error,
        ):
            install(Path("java"), releases.MC_1_18_2, Path(directory), "server")
        run.assert_called_once()
        message = str(error.exception)
        self.assertIn("forge server installation failed (exit 7)", message)
        self.assertIn("install-server.log: failed download", message)
        self.assertIn("install-server.err: connection lost", message)
        self.assertNotIn("old line", message)

    def test_forge_family_args_are_relocated_from_verified_installer_even_when_profile_moves(self):
        with TemporaryDirectory() as folder, patch.object(releases, "REPO", Path(folder)), redirect_stdout(io.StringIO()):
            root = releases.MC_1_21_1.root("neoforge")
            libraries = root / "server/libraries"
            neo = libraries / "net/neoforged/neoforge" / releases.MC_1_21_1.forge_version
            neo.mkdir(parents=True)
            for kind in ("universal", "server"):
                (neo / f"neoforge-{releases.MC_1_21_1.forge_version}-{kind}.jar").touch()
            args = "win_args.txt" if os.name == "nt" else "unix_args.txt"
            (neo / args).write_text("untrusted.Main", encoding="utf-8")
            (libraries / "first.jar").touch()
            second = libraries / "second.jar"
            second.touch()
            (root / "installer.jar").write_bytes(b"outdated installer")
            jar = root / f"neoforge-{releases.MC_1_21_1.forge_version}-installer.jar"
            with ZipFile(jar, "w") as archive:
                archive.writestr("data/" + args, "-DlibraryDirectory=libraries\n-p libraries/first.jar"
                                 + os.pathsep + "libraries/second.jar\nserver.Main")
            release = releases.MC_1_21_1._replace(installer_sha256=hashlib.sha256(jar.read_bytes()).hexdigest())
            system = "windows" if os.name == "nt" else "linux"
            with patch.object(releases, "MC_1_21_1", release):
                prepare_forge_server(Path("java"), system, release)
                launch = [json.loads(line) for line in (root / "server.args").read_text(encoding="utf-8").splitlines()]
                self.assertEqual(launch[-1], "server.Main")
                self.assertIn("-DlibraryDirectory=" + libraries.as_posix(), launch)
                self.assertEqual(launch[launch.index("-p") + 1].split(os.pathsep),
                                 [(libraries / "first.jar").as_posix(), second.as_posix()])
                second.unlink()
                with self.assertRaisesRegex(ValueError, "Missing installed"):
                    prepare_forge_server(Path("java"), system, release)

    def test_fabric_server_uses_bundle_without_client_assets_or_client_libraries(self):
        for version in (releases.CURRENT, releases.MC_1_18_2, releases.MC_1_17_1, releases.MC_1_16_5,
                        releases.MC_1_15_2, releases.MC_1_14_4):
            with self.subTest(version=version.minecraft):
                self.check_server_bundle(version)

    def check_server_bundle(self, version):
        profile = {"mainClass": "KnotServer", "libraries": [], "arguments": {"game": []}}
        canonical = json.dumps(profile, sort_keys=True, separators=(",", ":")).encode()
        server = {"url": "https://example.org/bundle", "sha1": hashlib.sha1(b"server").hexdigest()}
        manifest = json.dumps({"downloads": {"server": server}}).encode()
        release = version._replace(server_profile_sha256=hashlib.sha256(canonical).hexdigest(),
                                              base_sha1=hashlib.sha1(manifest).hexdigest(),
                                              api_sha256=hashlib.sha256(b"api").hexdigest())

        def download(url, **kwargs):
            if url.endswith("/server/json"):
                return io.BytesIO(canonical)
            if url.startswith("https://piston-meta.mojang.com/"):
                return io.BytesIO(manifest)
            if url == server["url"]:
                return io.BytesIO(b"server")
            if version == releases.MC_1_18_2:
                self.assertEqual(url, "https://cdn.modrinth.com/data/P7dR8mSH/versions/qk28POfr/"
                                      "fabric-api-0.77.0%2B1.18.2.jar")
                return io.BytesIO(b"api")
            if version == releases.MC_1_17_1:
                self.assertEqual(url, "https://cdn.modrinth.com/data/P7dR8mSH/versions/0.46.1%2B1.17/"
                                      "fabric-api-0.46.1%2B1.17.jar")
                return io.BytesIO(b"api")
            if version == releases.MC_1_16_5:
                self.assertEqual(url, "https://cdn.modrinth.com/data/P7dR8mSH/versions/0.42.0%2B1.16/"
                                      "fabric-api-0.42.0%2B1.16.jar")
                return io.BytesIO(b"api")
            if version == releases.MC_1_15_2:
                self.assertEqual(url, "https://cdn.modrinth.com/data/P7dR8mSH/versions/0.28.5%2B1.15/"
                                      "fabric-api-0.28.5%2B1.15.jar")
                return io.BytesIO(b"api")
            if version == releases.MC_1_14_4:
                self.assertEqual(url, "https://cdn.modrinth.com/data/P7dR8mSH/versions/0.28.5%2B1.14/"
                                      "fabric-api-0.28.5%2B1.14.jar")
                return io.BytesIO(b"api")
            if url.startswith(releases.FABRIC_MAVEN):
                return io.BytesIO(b"api")
            self.fail(url)

        with (
            TemporaryDirectory() as folder,
            patch.object(releases, "REPO", Path(folder) / "server path"),
            patch("urllib.request.urlopen", side_effect=download),
            patch("shutil.copyfile"), redirect_stdout(io.StringIO()),
        ):
            prepare_fabric("linux", release, server=True)
            root = release.root("fabric")
            self.assertFalse((root / "client.args").exists())
            args = [json.loads(line) for line in (root / "server.args").read_text(encoding="utf-8").splitlines()]
            self.assertEqual(args[-1], "KnotServer")
            self.assertEqual("-Dfabric-api.gametest.command=true" in args,
                             version in (releases.MC_1_17_1, releases.MC_1_18_2))
            self.assertEqual("--enable-native-access=ALL-UNNAMED" in args, version.java >= 17)
            self.assertEqual(Path(args[args.index("-cp") + 1]).read_bytes(), b"server")
            api, = [Path(arg.split("=", 1)[1]) for arg in args if arg.startswith("-Dfabric.addMods=")]
            self.assertEqual(api.read_bytes(), b"api")


if __name__ == "__main__":
    unittest.main()
