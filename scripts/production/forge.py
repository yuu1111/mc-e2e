import json
import os
import shutil
import subprocess
import urllib.request
from collections import deque
from pathlib import Path
from zipfile import ZipFile

from . import forge1112, releases
from .common import (
    client_artifacts,
    fetch,
    game_manifest,
    verify,
    write_launch,
    write_server,
)
from .releases import VERSIONS, Release

MIXIN_TWEAKER = "org.spongepowered.asm.launch.MixinTweaker"


def service_classpath(release: Release) -> list[str]:
    if release.minecraft == "1.11.2":
        return forge1112.launcher_classpath()
    names = VERSIONS.get(f"{release.minecraft}.forgeServices")
    if not names:
        return []
    paths = []
    directory = release.forge_build_directory / "forgegradle/libraries"
    adapter = VERSIONS.get(f"{release.minecraft}.forgeAdapter")
    if adapter:
        directory = releases.MULTIVER / "packages" / adapter / "build/libs"
        # Mixin's bundled launch service requires a newer ModLauncher, so it cannot share the launcher classpath.
        mixin = f"mixin-{VERSIONS[release.minecraft + '.forgeMixin']}.jar"
        verify(directory / mixin, VERSIONS[f"{release.minecraft}.sha256.{mixin}"], "sha256")
        for jar in (directory / "forge25-engine.jar", directory / "forge25-launcher.jar"):
            if not jar.is_file():
                raise ValueError(f"Missing Forge adapter: {jar}")
        paths.append((directory / "forge25-launcher.jar").as_posix())
    for name in names.split(","):
        digest = VERSIONS[f"{release.minecraft}.sha256.{name}"]
        jar = directory / name
        verify(jar, digest, "sha256")
        paths.append(jar.as_posix())
    return paths


def select_launch_target(args: list[str], target: str, side: str) -> None:
    index = args.index("--launchTarget") + 1
    if args[index:index + 1] != ["fml" + side]:
        raise ValueError(f"Expected the Forge {side} launch target")
    args[index] = target


def forge_installer(root: Path, release: Release) -> Path:
    jar = root / f"{release.forge_artifact}-{release.forge_version}-installer.jar"
    repo = VERSIONS[f"{release.forge_loader}.repository"].rstrip("/")
    url = f"{repo}/{release.group_path}/{release.forge_artifact}/{release.forge_version}/{jar.name}"
    fetch(
        jar,
        urllib.request.Request(url, headers={"User-Agent": "mc-e2e/1.0 (+https://github.com/yuu1111/mc-e2e)"}),
        release.installer_sha256,
        "sha256",
    )
    return jar


def seed_server_libraries(installer: Path, root: Path) -> None:
    with ZipFile(installer) as archive:
        for profile in ("install_profile.json", "version.json"):
            for library in json.loads(archive.read(profile))["libraries"]:
                artifact = library.get("downloads", {}).get("artifact")
                if not artifact or not artifact.get("url"):
                    continue
                path = Path(artifact["path"])
                if path.anchor or ".." in path.parts:
                    raise ValueError(f"Invalid library path: {path}")
                source = root / "client/libraries" / path
                target = root / "server/libraries" / path
                if not source.is_file() or target.exists():
                    continue
                verify(source, artifact["sha1"])
                target.parent.mkdir(parents=True, exist_ok=True)
                shutil.copyfile(source, target)
                verify(target, artifact["sha1"])


def seed_processors(installer: Path, target: Path, release: Release) -> None:
    with ZipFile(installer) as archive:
        libraries = json.loads(archive.read("install_profile.json"))["libraries"]
    for lib in libraries:
        if not lib["name"].startswith(("net.minecraftforge:installertools:", "net.minecraftforge:binarypatcher:")):
            continue
        artifact = lib["downloads"]["artifact"]
        path = Path(artifact["path"])
        if path.anchor or ".." in path.parts:
            raise ValueError(f"Invalid library path: {path}")
        source = release.forge_build_directory / "forgegradle/processors" / path.name
        verify(source, artifact["sha1"])
        destination = target / "libraries" / path
        destination.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(source, destination)
        verify(destination, artifact["sha1"])


def install(java: Path, release: Release, root: Path, side: str = "client") -> None:
    target = root / side
    target.mkdir(parents=True, exist_ok=True)
    installer = forge_installer(root, release)
    if side == "client":
        (target / "launcher_profiles.json").write_text('{"profiles":{}}\n', encoding="utf-8")
    elif release.forge_loader == "forge" and (root / "client/libraries").is_dir():
        seed_server_libraries(installer, root)
    if release.minecraft == "1.13.2":
        seed_processors(installer, target, release)
    env = os.environ.copy()
    for key in ("HOME", "APPDATA", "LOCALAPPDATA", "USERPROFILE"):
        env[key] = str(root)
    for key in ("JAVA_TOOL_OPTIONS", "JDK_JAVA_OPTIONS", "_JAVA_OPTIONS"):
        env.pop(key, None)
    log, err = root / f"install-{side}.log", root / f"install-{side}.err"
    with log.open("wb") as stdout, err.open("wb") as stderr:
        result = subprocess.run(
            [java, "-Duser.home=.", "-jar", installer, "--install" + side.capitalize(), side],
            cwd=root, env=env, stdout=stdout, stderr=stderr, check=False,
        )
    if result.returncode:
        tails = []
        for path in (log, err):
            with path.open(encoding="utf-8", errors="replace") as stream:
                tails.extend(f"{path.name}: {line.rstrip()[:512]}" for line in deque(stream, maxlen=20))
        raise RuntimeError("\n".join([
            f"{release.forge_loader} {side} installation failed (exit {result.returncode}); see {log} and {err}",
            *tails,
        ]))


def prepare_forge_server(java: Path, system: str, release: Release) -> None:
    root = release.root(release.forge_loader)
    if release.minecraft == "1.11.2":
        _, launcher, server = forge1112.install(forge_installer(root, release), release, root, "server",
                                                game_manifest(root, release))
        cp = os.pathsep.join([launcher.as_posix(), *service_classpath(release), server.as_posix()])
        write_server(root, [*forge1112.jvm_args(root, "SERVER"), "-cp", cp, VERSIONS["1.11.2.forgeServerMain"],
                            "--tweakClass", forge1112.TWEAKER], release)
        return
    libraries = root / "server/libraries"
    platform_args = "win_args.txt" if system == "windows" else "unix_args.txt"
    neo = libraries / release.group_path / release.forge_artifact / release.forge_version
    name = f"{release.forge_artifact}-{release.forge_version}"
    if release.minecraft in ("1.12.2", "1.13.2", "1.14.4", "1.15.2", "1.16.5"):
        launcher = root / "server" / f"{name}.jar"
        if not launcher.exists():
            install(java, release, root, "server")
        with ZipFile(forge_installer(root, release)) as installer:
            profile = json.loads(installer.read("version.json"))
            setup = json.loads(installer.read("install_profile.json"))
        artifacts = {lib["name"]: lib["downloads"]["artifact"]
                     for lib in profile["libraries"] + setup["libraries"]}
        module = ":".join(release.module)
        verify(launcher, artifacts[module]["sha1"])
        if release.minecraft == "1.12.2":
            # Forge 14 launches the vanilla server via its manifest rather than patching a server JAR.
            server = root / "server" / f"minecraft_server.{release.minecraft}.jar"
            verify(server, game_manifest(root, release)["downloads"]["server"]["sha1"])
            for library in profile["libraries"]:
                if library["name"] != module:
                    artifact = library["downloads"]["artifact"]
                    verify(libraries / artifact["path"], artifact["sha1"])
            cp = os.pathsep.join([launcher.as_posix(), *service_classpath(release), server.as_posix()])
            write_server(root, ["-cp", cp, VERSIONS[f"{release.minecraft}.forgeServerMain"],
                                "--tweakClass", MIXIN_TWEAKER], release)
            return
        verify(neo / f"{name}-universal.jar", artifacts[module + ":universal"]["sha1"])
        verify(neo / f"{name}-server.jar", setup["data"]["PATCHED_SHA"]["server"].strip("'"))
        args = ["-jar", launcher.as_posix()]
        if services := service_classpath(release):
            # -jar ignores the extra service providers on the classpath.
            args = ["-cp", os.pathsep.join([launcher.as_posix(), *services]), VERSIONS[f"{release.minecraft}.forgeServerMain"]]
            if target := VERSIONS.get(f"{release.minecraft}.forgeServerTarget"):
                with ZipFile(launcher) as jar:
                    manifest = jar.read("META-INF/MANIFEST.MF").decode().replace("\r\n ", "")
                line, = (line for line in manifest.splitlines() if line.startswith("ServerLaunchArgs: "))
                args.extend(line.split()[1:])
                select_launch_target(args, target, "server")
        write_server(root, args, release)
        return
    if not (neo / platform_args).exists():
        install(java, release, root, "server")
    with ZipFile(forge_installer(root, release)) as installer:
        template = installer.read("data/" + platform_args).decode("utf-8")
    patched = (neo / f"{name}-server.jar" if release != releases.CURRENT else
               libraries / release.group_path / "minecraft-server-patched" / release.forge_version /
               f"minecraft-server-patched-{release.forge_version}.jar")
    for jar in (patched, neo / f"{name}-universal.jar"):
        if not jar.is_file():
            raise ValueError(f"Missing installed {jar}")
    args = []
    if release != releases.CURRENT and release.forge_game_test:
        args.append(f"-D{release.forge_artifact}.enableGameTest=true")
    for arg in template.split():
        if arg == "-DlibraryDirectory=libraries":
            arg = "-DlibraryDirectory=" + libraries.as_posix()
        elif "libraries/" in arg:
            prefix, sep, value = arg.rpartition("=")
            paths = [root / "server" / p for p in value.split(os.pathsep)]
            for path in paths:
                if not path.is_file():
                    raise ValueError(f"Missing installed {path}")
            arg = prefix + sep + os.pathsep.join(path.as_posix() for path in paths)
        args.append(arg)
    write_server(root, args, release)


def launchwrapper_client(root: Path, system: str, release: Release, loader: dict, base: dict, jar: Path,
                         universal: Path | None = None) -> None:
    libraries = root / "client/libraries"
    natives = root / "client/natives" / system
    # LaunchWrapper must not see both Forge and vanilla versions of Log4j.
    overridden = {lib["name"].rsplit(":", 1)[0] for lib in loader["libraries"]}
    vanilla = [lib for lib in base["libraries"] if lib["name"].rsplit(":", 1)[0] not in overridden]
    paths = [universal.as_posix()] if universal else []
    for lib in loader["libraries"] + vanilla:
        classifier = lib.get("natives", {}).get(system)
        for artifact in client_artifacts([lib], system):
            path = libraries / artifact["path"]
            fetch(path, artifact["url"], artifact["sha1"])
            if classifier and artifact == lib["downloads"]["classifiers"][classifier]:
                # LWJGL 2 does not extract native libraries from the classpath.
                natives.mkdir(parents=True, exist_ok=True)
                with ZipFile(path) as archive:
                    for entry in archive.namelist():
                        if entry.endswith((".dll", ".so")) and Path(entry).name == entry:
                            (natives / entry).write_bytes(archive.read(entry))
            else:
                paths.append(path.as_posix())
    paths.extend(service_classpath(release))
    args = loader["minecraftArguments"].split()
    tweaker = args[args.index("--tweakClass") + 1]
    mixin = forge1112.TWEAKER if release.minecraft == "1.11.2" else MIXIN_TWEAKER
    jvm = forge1112.jvm_args(root, "CLIENT") if release.minecraft == "1.11.2" else []
    loader["arguments"] = {"versionType": args[args.index("--versionType") + 1],
                           "game": ["--userType", "legacy", "--tweakClass", tweaker, "--tweakClass", mixin]}
    write_launch(root, base["assetIndex"], loader, paths, jar, jvm, release.forge_profile, release, natives.as_posix())


def prepare_forge_client(java: Path, system: str, release: Release) -> None:
    root = release.root(release.forge_loader)
    if release.minecraft == "1.11.2":
        base = game_manifest(root, release)
        loader, universal, jar = forge1112.install(forge_installer(root, release), release, root, "client", base)
        launchwrapper_client(root, system, release, loader, base, jar, universal)
        return
    client = root / "client"
    libraries = client / "libraries"
    neo = release.forge_profile
    client.mkdir(parents=True, exist_ok=True)
    vanilla = client / "versions" / release.minecraft / f"{release.minecraft}.json"
    jar = vanilla.with_suffix(".jar")
    profile = client / "versions" / neo / f"{neo}.json"
    if not profile.exists():
        install(java, release, root)
    verify(profile, release.profile_sha1)
    base = game_manifest(root, release)
    loader = json.loads(profile.read_bytes())
    verify(jar, base["downloads"]["client"]["sha1"])
    if release.minecraft == "1.12.2":
        launchwrapper_client(root, system, release, loader, base, jar)
        return
    patched = (release.forge_artifact, "-client") if release != releases.CURRENT else ("minecraft-client-patched", "")
    for artifact, suffix in (patched, (release.forge_artifact, "-universal")):
        folder = libraries / release.group_path / artifact / release.forge_version
        if not (folder / f"{artifact}-{release.forge_version}{suffix}.jar").is_file():
            raise ValueError(f"Missing installed {artifact}")
    if release.minecraft == "1.13.2":
        with ZipFile(forge_installer(root, release)) as installer:
            setup = json.loads(installer.read("install_profile.json"))
        module = ":".join(release.module) + ":universal"
        universal, = (lib["downloads"]["artifact"] for lib in setup["libraries"] if lib["name"] == module)
        name = f"{release.forge_artifact}-{release.forge_version}"
        forge = libraries / release.group_path / release.forge_artifact / release.forge_version
        verify(forge / f"{name}-universal.jar", universal["sha1"])
        verify(forge / f"{name}-client.jar", setup["data"]["PATCHED_SHA"]["client"].strip("'"))

    paths = []
    for download in client_artifacts(loader["libraries"] + base["libraries"], system):
        path = libraries / download["path"]
        fetch(path, download.get("url", ""), download["sha1"])
        paths.append(path.as_posix())
    paths.extend(service_classpath(release))
    if target := VERSIONS.get(f"{release.minecraft}.forgeClientTarget"):
        select_launch_target(loader["arguments"]["game"], target, "client")
    jvm = [arg.replace("${library_directory}", libraries.as_posix())
              .replace("${classpath_separator}", os.pathsep)
              .replace("${version_name}", release.minecraft) for arg in loader["arguments"].get("jvm", [])]
    if release.java == 8:
        jvm = [arg for arg in jvm if not arg.startswith(("--add-exports=", "--add-opens="))]
    if release.forge_artifact == "forge" and release.forge_game_test:
        jvm.append("-Dforge.enableGameTest=true")
    write_launch(root, base["assetIndex"], loader, paths, jar, jvm, neo, release)
