import argparse
import hashlib
import json
import os
import platform
import re
import shutil
import subprocess
import sys
import tempfile
import urllib.parse
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from typing import NamedTuple
from zipfile import ZipFile

REPO = Path(__file__).resolve().parents[1]
MULTIVER = Path(os.environ.get("ORG_GRADLE_PROJECT_multiverRoot", REPO.parent / "mc-multiver"))
CATALOG = MULTIVER / "packages/plugin/src/main/resources/io/github/yuu1111/mcmultiver/minecraft.properties"
VERSIONS = dict(line.strip().split("=", 1) for line in CATALOG.read_text(encoding="utf-8").splitlines()
                if line.strip() and not line.lstrip().startswith(("#", "!")))
FABRIC_LOADER = VERSIONS["fabric.loader"]
FABRIC_MAVEN = "https://maven.fabricmc.net/"
FABRIC_LOADER_SHA256 = "d0c5a082e07410aaff9de7ab196aa6b4236002870f9ba3ad5c1260fcce5110ad"


class Release(NamedTuple):
    minecraft: str
    base_sha1: str
    installer_sha256: str
    profile_sha1: str
    api_sha256: str
    fabric_profile_sha256: str
    server_profile_sha256: str
    intermediary_sha256: str = ""
    api_distribution: str = ""

    @property
    def java(self) -> int:
        return int(VERSIONS[f"{self.minecraft}.java"])

    @property
    def fabric_api(self) -> str:
        return VERSIONS[f"{self.minecraft}.fabricApi"]

    @property
    def forge_loader(self) -> str:
        return VERSIONS[f"{self.minecraft}.forgeLoader"]

    @property
    def loaders(self) -> tuple[str, str]:
        return self.forge_loader, "fabric"

    @property
    def forge_project(self) -> str:
        return "neo" if self.forge_loader == "neoforge" else self.forge_loader

    @property
    def module(self) -> list[str]:
        return VERSIONS[f"{self.minecraft}.forgeModule"].split(":")

    @property
    def group_path(self) -> str:
        return self.module[0].replace(".", "/")

    @property
    def forge_version(self) -> str:
        return self.module[2]

    @property
    def forge_artifact(self) -> str:
        return self.module[1]

    @property
    def forge_profile(self) -> str:
        if self.forge_artifact == "forge":
            return self.forge_version.replace("-", "-forge-", 1)
        return f"neoforge-{self.forge_version}"

    def root(self, loader: str) -> Path:
        suffix = "-fabric" if loader == "fabric" else ""
        if self.minecraft != "26.4.1":
            suffix += "-" + self.minecraft
        return REPO / "artifacts" / ("production" + suffix)


CURRENT = Release(
    "26.4.1", "9e644161ef390571bf01f72f722d6a428aedbbfd",
    "48b18a9dc94dc87e201bd9b8f3db4207efe09640c05c321e8ce7d0b87014c2df",
    "c4f0965ecef9d202ce82988584403706596d8d9c",
    "f12968c58ba86ada3840f3cab59db7e695974498b7aa85f7b8c759201a1f977b",
    "f1584f648c8beba6409d19561a64696b9452a6f085383edaaaaf54d6ab714621",
    "266f2ab087116e4e40e4bffb984711503d3eafd84e41dd33a3e6b23e1a59ff66",
)
LEGACY = Release(
    "1.21.1", "46a0d7e24a0c94496e0390bbe6e6c416d1ee16be",
    "055acc0e97ab089923f47359a3d1395e11a5e571fe152ace0af1f27745d3696c",
    "733647e2fa285d4960626d09bb75fb2749810683",
    "45eaea339da225d036151f1781566fd57359679f565e4677e040e448617db86d",
    "700c0bd619805246f3146c7cccbcae6e822f403e45cea99ece1b4e65812128b4",
    "d0fc7f7b42d492260bc247e87d5f989b5ee1c6dc01dad44a2c418fe36c372e8f",
    "6059157dfb4a536ec151697004f74f6004b7d346b289c2f89849e0e585aa36fa",
)
BRIDGE120 = Release(
    "1.20.1", "1b7bc59c96a8f0461b9adc15cbe7d3985b2d6004",
    "c1ea1c3be532c4444004efd7f9cc71e1590d010ff44845b93effba61e3bd1526",
    "18e149830d498b5137259861e07c0c87f69a85f1",
    "a3800ddf4f17e659702a3dd3df7cf8422d7362be257bbe56770b530487f682ca",
    "df9679415b86b7ba669c07a7049f835333e19d1dc3ac7042f6d5aa82b4353f23",
    "ea99befee8c5a8552893e50ed7dfc6be4539e50a713059fc3fc025645eb7f3a9",
    "caa3fd87dd353fc826a109a2d16f886d6519b47422e3a77cfa0ba8be5829a21e",
)
BRIDGE119 = Release(
    "1.19.2", "9ffd2bd611f007a11d9f1429f74b3d01bb8e84eb",
    "4869e60456321e99eb5120ae39171c382c27a05858cdfd4b90ff123e3750e681",
    "d1a543f2917ce6335c5d91724c3addc4ed008d7f",
    "0fc62744a38f629fe0840893713e6a111ed1263719f93e499c990688811824ec",
    "84c06f6416ee0edbff26908d65ffd654cacc9eff3ac37b7144f093c80e9c082f",
    "2396edfc28ac8a80cbb9fa6f6fb86e8d4c0127a9833867712e237c288729f803",
    "a98525d120f1fca94c224253ebf6f0206a0e401f1797139c40977cc6bdf58e07",
)
BRIDGE118 = Release(
    "1.18.2", "1a561f13f2d007d968f01636e726bbb5aabbf01f",
    "dcff493f6c2212bdf6ae087f98029cd317a79759ab1009dce23e63e7dba0e216",
    "42f08586622d91cd9e0c5613bb4118ebb9099038",
    "6f822fb5aa481b4a6c1cfb8612bbfecc62a58e69d2c792f61a0eafa580e75999",
    "2cfff2b3a7543bccc30196918c71c97f6980f920783da150a4c192646fc579fd",
    "afbf434b74088e550e38691265f28431279cd8a13aa0ba9cb5512c9e96e2743e",
    "c81ff5f544881baa84eb5b04720805bb9fed40494715688fc881655cdf4b352e",
    # The Maven aggregate lacks the nested runtime modules on this release.
    api_distribution="https://cdn.modrinth.com/data/P7dR8mSH/versions/qk28POfr/",
)
BRIDGES = {"bridge120": BRIDGE120, "bridge119": BRIDGE119, "bridge118": BRIDGE118}


def verify(path: Path, expected: str, algorithm: str = "sha1") -> None:
    with path.open("rb") as stream:
        if hashlib.file_digest(stream, algorithm).hexdigest() != expected.lower():
            raise ValueError(f"Hash mismatch: {path}")


def fetch(path: Path, url: str | urllib.request.Request, expected: str, algorithm: str = "sha1") -> None:
    if path.exists():
        verify(path, expected, algorithm)
        return
    path.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=path.parent) as directory:
        temp = Path(directory) / path.name
        with urllib.request.urlopen(url, timeout=120) as response, temp.open("wb") as stream:
            shutil.copyfileobj(response, stream)
        verify(temp, expected, algorithm)
        temp.replace(path)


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


def install(java: Path, release: Release, root: Path, side: str = "client") -> None:
    target = root / side
    target.mkdir(parents=True, exist_ok=True)
    installer = forge_installer(root, release)
    if side == "client":
        (target / "launcher_profiles.json").write_text('{"profiles":{}}\n', encoding="utf-8")
    env = os.environ.copy()
    for key in ("HOME", "APPDATA", "LOCALAPPDATA", "USERPROFILE"):
        env[key] = str(root)
    for key in ("JAVA_TOOL_OPTIONS", "JDK_JAVA_OPTIONS", "_JAVA_OPTIONS"):
        env.pop(key, None)
    log, err = root / f"install-{side}.log", root / f"install-{side}.err"
    with log.open("wb") as stdout, err.open("wb") as stderr:
        result = subprocess.run(
            [java, "-Duser.home=.", "-jar", installer, "--install" + side.capitalize(), side],
            cwd=root, env=env, stdout=stdout, stderr=stderr,
        )
    if result.returncode:
        raise RuntimeError(f"{release.forge_loader} installation failed; see {log} and {err}")


def assets_root(index: dict, release: Release) -> Path:
    project = (REPO / "packages/agent-client" if release == CURRENT else
               REPO / ".multiver/legacy" / release.minecraft / release.forge_project)
    props = project / "build/moddev/minecraft_assets.properties"
    for line in props.read_text(encoding="utf-8").splitlines():
        if line.startswith("assets_root="):
            value = line.split("=", 1)[1]
            assets = Path(re.sub(r"\\(u[0-9a-fA-F]{4}|.)", unescape, value))
            if assets.parts[-2:] == ("neoformruntime", "assets"):
                verify(assets / "indexes" / f"{index['id']}.json", index["sha1"])
                return assets
    raise ValueError("Expected the NeoFormRuntime assets cache")


def unescape(match: re.Match) -> str:
    value = match[1]
    return chr(int(value[1:], 16)) if len(value) == 5 else value


def compatible(lib: dict, system: str) -> bool:
    if lib["name"].endswith(("-arm64", "-arm32", "-x86")):
        return False
    allowed = not lib.get("rules")
    for rule in lib.get("rules", []):
        target = rule.get("os", {})
        if target.get("name", system) != system:
            continue
        if target.get("arch", "amd64") not in ("amd64", "x86_64"):
            continue
        allowed = rule["action"] == "allow"
    return allowed


def client_artifacts(libraries: list[dict], system: str):
    for lib in libraries:
        if not compatible(lib, system):
            continue
        yield lib["downloads"]["artifact"]
        classifier = lib.get("natives", {}).get(system)
        if classifier:
            yield lib["downloads"]["classifiers"][classifier]


def fabric_profile(path: Path, release: Release, server: bool) -> dict:
    endpoint = "server" if server else "profile"
    checksum = release.server_profile_sha256 if server else release.fabric_profile_sha256
    if not path.exists():
        url = f"https://meta.fabricmc.net/v2/versions/loader/{release.minecraft}/{FABRIC_LOADER}/{endpoint}/json"
        with urllib.request.urlopen(url, timeout=120) as response:
            profile = json.load(response)
        # Fabric Meta regenerates timestamps even for an unchanged loader release.
        profile.pop("time", None)
        profile.pop("releaseTime", None)
        canonical = json.dumps(profile, sort_keys=True, separators=(",", ":")).encode()
        path.parent.mkdir(parents=True, exist_ok=True)
        with tempfile.TemporaryDirectory(dir=path.parent) as directory:
            temp = Path(directory) / path.name
            temp.write_bytes(canonical)
            verify(temp, checksum, "sha256")
            temp.replace(path)
    verify(path, checksum, "sha256")
    return json.loads(path.read_bytes())


def game_manifest(root: Path, release: Release) -> dict:
    # The installer follows mutable metadata even when the game version stays the same.
    path = root / "manifests" / f"{release.base_sha1}.json"
    url = f"https://piston-meta.mojang.com/v1/packages/{release.base_sha1}/{release.minecraft}.json"
    fetch(path, url, release.base_sha1)
    return json.loads(path.read_bytes())


def prepare_fabric(system: str, release: Release, server: bool) -> None:
    root = release.root("fabric")
    side = "server" if server else "client"
    target = root / side
    libraries = target / "libraries"
    vanilla = target / "versions" / release.minecraft / f"{release.minecraft}.json"
    base = game_manifest(root, release)
    loader = fabric_profile(target / "versions" / f"fabric-loader-{FABRIC_LOADER}-{release.minecraft}.json", release, server)
    jar = vanilla.with_suffix(".jar")
    game = base["downloads"][side]
    api = f"net/fabricmc/fabric-api/fabric-api/{release.fabric_api}/fabric-api-{release.fabric_api}.jar"
    api_url = FABRIC_MAVEN + api
    if release.api_distribution:
        api = "distribution/" + Path(api).name
        api_url = release.api_distribution + urllib.parse.quote(Path(api).name)
    downloads = [(jar, game["url"], game["sha1"], "sha1"),
                 (libraries / api, api_url, release.api_sha256, "sha256")]
    paths = []
    for lib in loader["libraries"]:
        group, name, version = lib["name"].split(":")
        relative = f"{group.replace('.', '/')}/{name}/{version}/{name}-{version}.jar"
        if name == "fabric-loader":
            checksum = FABRIC_LOADER_SHA256
        elif name == "intermediary":
            checksum = release.intermediary_sha256
        else:
            checksum = lib["sha256"]
        downloads.append((libraries / relative, lib["url"] + relative, checksum, "sha256"))
        paths.append((libraries / relative).as_posix())
    if not server:
        for artifact in client_artifacts(base["libraries"], system):
            path = libraries / artifact["path"]
            downloads.append((path, artifact["url"], artifact["sha1"], "sha1"))
            paths.append(path.as_posix())
    with ThreadPoolExecutor(max_workers=6) as pool:
        for job in [pool.submit(fetch, *entry) for entry in dict.fromkeys(downloads)]:
            job.result()
    log_config = root / "log4j2.xml"
    shutil.copyfile(REPO / "packages/fabric/log4j2.xml", log_config)
    jvm = [*loader["arguments"]["jvm"], f"-Dlog4j.configurationFile={log_config.as_uri()}",
           f"-Dfabric.addMods={(libraries / api).as_posix()}"]
    if release != CURRENT:
        jvm.append("-Dfabric-api.gametest.command=true")
    if server:
        write_server(root, [*jvm, "-cp", os.pathsep.join([*paths, jar.as_posix()]),
                            loader["mainClass"], *loader["arguments"]["game"]])
    else:
        write_launch(root, base["assetIndex"], loader, paths, jar, jvm, loader["id"], release)


def prepare_forge_server(java: Path, system: str, release: Release) -> None:
    root = release.root(release.forge_loader)
    libraries = root / "server/libraries"
    platform_args = "win_args.txt" if system == "windows" else "unix_args.txt"
    neo = libraries / release.group_path / release.forge_artifact / release.forge_version
    name = f"{release.forge_artifact}-{release.forge_version}"
    if not (neo / platform_args).exists():
        install(java, release, root, "server")
    with ZipFile(forge_installer(root, release)) as installer:
        template = installer.read("data/" + platform_args).decode("utf-8")
    patched = (neo / f"{name}-server.jar" if release != CURRENT else
               libraries / release.group_path / "minecraft-server-patched" / release.forge_version /
               f"minecraft-server-patched-{release.forge_version}.jar")
    for jar in (patched, neo / f"{name}-universal.jar"):
        if not jar.is_file():
            raise ValueError(f"Missing installed {jar}")
    args = [f"-D{release.forge_artifact}.enableGameTest=true"] if release != CURRENT else []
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
    write_server(root, args)


def write_server(root: Path, args: list[str]) -> None:
    write_args(root / "server.args", ["-Xmx4G", "-Duser.home=.", "--enable-native-access=ALL-UNNAMED", *args])


def prepare(java: Path, system: str, release: Release) -> None:
    root = release.root(release.forge_loader)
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
    patched = (release.forge_artifact, "-client") if release != CURRENT else ("minecraft-client-patched", "")
    for artifact, suffix in (patched, (release.forge_artifact, "-universal")):
        folder = libraries / release.group_path / artifact / release.forge_version
        if not (folder / f"{artifact}-{release.forge_version}{suffix}.jar").is_file():
            raise ValueError(f"Missing installed {artifact}")

    paths = []
    for download in client_artifacts(loader["libraries"] + base["libraries"], system):
        path = libraries / download["path"]
        fetch(path, download.get("url", ""), download["sha1"])
        paths.append(path.as_posix())
    jvm = [arg.replace("${library_directory}", libraries.as_posix())
              .replace("${classpath_separator}", os.pathsep)
              .replace("${version_name}", release.minecraft) for arg in loader["arguments"]["jvm"]]
    if release.forge_artifact == "forge":
        jvm.append("-Dforge.enableGameTest=true")
    write_launch(root, base["assetIndex"], loader, paths, jar, jvm, neo, release)


def write_launch(root: Path, index: dict, loader: dict, paths: list[str], jar: Path,
                 jvm: list[str], version: str, release: Release) -> None:
    assets = assets_root(index, release)
    paths.append(jar.as_posix())
    classpath = os.pathsep.join(dict.fromkeys(paths))
    launch = [
        "-Xmx4G", "-Duser.home=.", "-XX:StackShadowPages=32", "--enable-native-access=ALL-UNNAMED",
        "--add-exports", "java.base/jdk.internal.misc=ALL-UNNAMED",
        "-Djava.library.path=./natives/java", "-Djna.tmpdir=./natives/jna",
        "-Dorg.lwjgl.system.SharedLibraryExtractPath=./natives/lwjgl", "-Dio.netty.native.workdir=./natives/netty",
        *jvm, "-cp", classpath, loader["mainClass"],
        "--username", "Mce2eDev", "--uuid", "00000000-0000-4000-8000-000000000009", "--accessToken", "0",
        "--version", version, "--versionType", "release", "--gameDir", ".",
        "--assetsDir", assets.as_posix(), "--assetIndex", index["id"],
        *loader["arguments"]["game"],
    ]
    write_args(root / "client.args", launch)


def write_args(output: Path, launch: list[str]) -> None:
    output.write_text("".join(json.dumps(arg, ensure_ascii=False) + "\n" for arg in launch), encoding="utf-8")
    print(f"Prepared {output}")


def releases() -> dict[str, Release]:
    return {release.minecraft: release for release in (CURRENT, LEGACY, BRIDGE120, BRIDGE119, BRIDGE118)}


def main() -> None:
    parser = argparse.ArgumentParser(description="Prepare a verified NeoForge, Forge or Fabric production client or server without launching Minecraft.")
    parser.add_argument("--loader", choices=("neoforge", "forge", "fabric"))
    supported = releases()
    parser.add_argument("--minecraft", choices=supported, default=CURRENT.minecraft)
    parser.add_argument("--java", default="java", help="Java executable for the selected Minecraft release")
    parser.add_argument("--server", action="store_true", help="Prepare server.args instead of client.args")
    args = parser.parse_args()
    release = supported[args.minecraft]
    if args.loader and args.loader not in release.loaders:
        parser.error(f"Unsupported loader {args.loader} for Minecraft {release.minecraft}")
    system = platform.system().lower()
    if system not in ("windows", "linux") or platform.machine().lower() not in ("amd64", "x86_64"):
        parser.error("Windows or Linux x64 is required")
    executable = shutil.which(args.java)
    if not executable:
        parser.error(f"Java executable not found: {args.java}")
    java = Path(executable).absolute()
    version = subprocess.run([java, "-version"], stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    if version.returncode or not re.search(rf'version "{release.java}[."]'.encode(), version.stdout):
        parser.error(f"Java {release.java} is required for Minecraft {release.minecraft}")
    if args.loader == "fabric":
        prepare_fabric(system, release, args.server)
    elif args.server:
        prepare_forge_server(java, system, release)
    else:
        prepare(java, system, release)


if __name__ == "__main__":
    try:
        main()
    except (OSError, RuntimeError, ValueError, KeyError) as error:
        sys.exit(str(error))
