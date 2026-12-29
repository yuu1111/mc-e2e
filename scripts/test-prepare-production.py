import hashlib
import importlib.util
import io
import json
import os
import sys
import unittest
from contextlib import redirect_stderr, redirect_stdout
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest.mock import patch
from zipfile import ZipFile

script = Path(__file__).with_name("prepare-production.py")
spec = importlib.util.spec_from_file_location("production", script)
production = importlib.util.module_from_spec(spec)
spec.loader.exec_module(production)


class ProductionClientTest(unittest.TestCase):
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
            if url.startswith(production.FABRIC_MAVEN + "net/fabricmc/fabric-api/"):
                return io.BytesIO(b"api")
            return io.BytesIO({"https://game/client": jar,
                               "https://game/lwjgl": b"lwjgl",
                               "https://game/windows": b"windows",
                               "https://loader/net/fabricmc/fabric-loader/1/fabric-loader-1.jar": b"loader"}[url])

        with TemporaryDirectory() as folder:
            root = Path(folder) / "Fabric client"
            with (
                patch.object(production.Release, "root", return_value=root),
                patch.multiple(production, FABRIC_LOADER_SHA256=hashlib.sha256(b"loader").hexdigest(),
                               CURRENT=production.CURRENT._replace(
                                   base_sha1=hashlib.sha1(manifest).hexdigest(),
                                   fabric_profile_sha256=hashlib.sha256(canonical).hexdigest(),
                                   api_sha256=hashlib.sha256(b"api").hexdigest())),
                patch.object(production, "assets_root", return_value=Path(folder)),
                patch("urllib.request.urlopen", side_effect=download),
                patch.object(sys, "argv", [str(script), "--loader", "fabric"]),
                patch("platform.system", return_value="Windows"),
                patch("platform.machine", return_value="AMD64"),
                patch("shutil.which", return_value="java"),
                patch("subprocess.run") as java,
                redirect_stdout(io.StringIO()),
            ):
                java.return_value.returncode = 0
                java.return_value.stdout = b'openjdk version "25"'
                production.main()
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
                    production.main()

    def test_legacy_forge_family_prepares_separate_verified_module_paths(self):
        for name, mc, java, group, artifact, profile in (
            ("LEGACY", "1.21.1", 21, "net/neoforged", "neoforge", "neoforge-21.1.269"),
            ("BRIDGE120", "1.20.1", 17, "net/neoforged", "forge", "1.20.1-forge-47.1.106"),
            ("BRIDGE119", "1.19.2", 17, "net/minecraftforge", "forge", "1.19.2-forge-43.5.0"),
            ("BRIDGE118", "1.18.2", 17, "net/minecraftforge", "forge", "1.18.2-forge-40.3.12"),
        ):
            with self.subTest(minecraft=mc):
                self.check_forge_client(name, mc, java, group, artifact, profile)

    def check_forge_client(self, name, mc, java_version, group, artifact, profile):
        jar = mc.encode()
        game = {"sha1": hashlib.sha1(jar).hexdigest()}
        vanilla = json.dumps({"assetIndex": {"id": "17"}, "downloads": {"client": game}, "libraries": []}).encode()
        loader = json.dumps({
            "mainClass": "BootstrapLauncher", "libraries": [],
            "arguments": {"game": [], "jvm": [
                "-DignoreList=client-extra,${version_name}.jar",
                "-p", "${library_directory}/a.jar${classpath_separator}${library_directory}/b.jar"]},
        }).encode()
        release = getattr(production, name)._replace(
            base_sha1=hashlib.sha1(vanilla).hexdigest(), profile_sha1=hashlib.sha1(loader).hexdigest())
        with (
            TemporaryDirectory() as folder,
            patch.object(production, name, release),
            patch.object(production, "REPO", Path(folder)),
            patch.object(production, "assets_root", return_value=Path(folder)),
            patch.object(sys, "argv", [str(script), "--minecraft", mc]),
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
                production.main()
            self.assertFalse(root.exists())
            java.return_value.stdout = f'openjdk version "{java_version}.0.2"'.encode()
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
                production.main()
            with patch("urllib.request.urlopen", return_value=io.BytesIO(vanilla)), self.assertRaisesRegex(ValueError, "Missing installed"):
                production.main()
            (mods / (neo + "-client.jar")).touch()
            production.main()
            args = [json.loads(line) for line in (root / "client.args").read_text(encoding="utf-8").splitlines()]
            self.assertIn(f"-DignoreList=client-extra,{mc}.jar", args)
            self.assertEqual(args[args.index("--version") + 1], profile)
            if artifact == "forge":
                self.assertIn("-Dforge.enableGameTest=true", args)
            self.assertEqual(args[args.index("-p") + 1].split(os.pathsep),
                             [(libraries / name).as_posix() for name in ("a.jar", "b.jar")])


class ProductionServerTest(unittest.TestCase):
    def test_forge_family_args_are_relocated_from_verified_installer_even_when_profile_moves(self):
        with TemporaryDirectory() as folder, patch.object(production, "REPO", Path(folder)), redirect_stdout(io.StringIO()):
            root = production.LEGACY.root("neoforge")
            libraries = root / "server/libraries"
            neo = libraries / "net/neoforged/neoforge" / production.LEGACY.forge_version
            neo.mkdir(parents=True)
            for kind in ("universal", "server"):
                (neo / f"neoforge-{production.LEGACY.forge_version}-{kind}.jar").touch()
            args = "win_args.txt" if os.name == "nt" else "unix_args.txt"
            (neo / args).write_text("untrusted.Main", encoding="utf-8")
            (libraries / "first.jar").touch()
            second = libraries / "second.jar"
            second.touch()
            (root / "installer.jar").write_bytes(b"outdated installer")
            jar = root / f"neoforge-{production.LEGACY.forge_version}-installer.jar"
            with ZipFile(jar, "w") as archive:
                archive.writestr("data/" + args, "-DlibraryDirectory=libraries\n-p libraries/first.jar"
                                 + os.pathsep + "libraries/second.jar\nserver.Main")
            release = production.LEGACY._replace(installer_sha256=hashlib.sha256(jar.read_bytes()).hexdigest())
            system = "windows" if os.name == "nt" else "linux"
            with patch.object(production, "LEGACY", release):
                production.prepare_forge_server(Path("java"), system, release)
                launch = [json.loads(line) for line in (root / "server.args").read_text(encoding="utf-8").splitlines()]
                self.assertEqual(launch[-1], "server.Main")
                self.assertIn("-DlibraryDirectory=" + libraries.as_posix(), launch)
                self.assertEqual(launch[launch.index("-p") + 1].split(os.pathsep),
                                 [(libraries / "first.jar").as_posix(), second.as_posix()])
                second.unlink()
                with self.assertRaisesRegex(ValueError, "Missing installed"):
                    production.prepare_forge_server(Path("java"), system, release)

    def test_fabric_server_uses_bundle_without_client_assets_or_client_libraries(self):
        for version in (production.CURRENT, production.BRIDGE118):
            with self.subTest(version=version.minecraft):
                self.check_server_bundle(version)

    def check_server_bundle(self, version):
        profile = {"mainClass": "KnotServer", "libraries": [], "arguments": {"game": [], "jvm": []}}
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
            if version == production.BRIDGE118:
                self.assertEqual(url, "https://cdn.modrinth.com/data/P7dR8mSH/versions/qk28POfr/"
                                      "fabric-api-0.77.0%2B1.18.2.jar")
                return io.BytesIO(b"api")
            if url.startswith(production.FABRIC_MAVEN):
                return io.BytesIO(b"api")
            self.fail(url)

        with (
            TemporaryDirectory() as folder,
            patch.object(production, "REPO", Path(folder) / "server path"),
            patch("urllib.request.urlopen", side_effect=download),
            patch("shutil.copyfile"), redirect_stdout(io.StringIO()),
        ):
            production.prepare_fabric("linux", release, server=True)
            root = release.root("fabric")
            self.assertFalse((root / "client.args").exists())
            args = [json.loads(line) for line in (root / "server.args").read_text(encoding="utf-8").splitlines()]
            self.assertEqual(args[-1], "KnotServer")
            self.assertEqual(Path(args[args.index("-cp") + 1]).read_bytes(), b"server")
            api, = [Path(arg.split("=", 1)[1]) for arg in args if arg.startswith("-Dfabric.addMods=")]
            self.assertEqual(api.read_bytes(), b"api")


if __name__ == "__main__":
    unittest.main()
