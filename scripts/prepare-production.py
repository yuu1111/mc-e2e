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
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

REPO = Path(__file__).resolve().parents[1]
ROOT = REPO / "artifacts/production"
CLIENT = ROOT / "client"
LIBRARIES = CLIENT / "libraries"
MC = "26.4.1"
VERSION = "26.4.1.5-beta"
NEO = f"neoforge-{VERSION}"
INSTALLER_SHA256 = "dc46bd565faaaaba090e622605b532739720dd5fc05ce8a8018dc8efefcbaa1e"
BASE_SHA1 = "2e78ccd27d8b41f8450ba452a9d47689ee544578"
PROFILE_SHA1 = "ed4eb5cbcc2d7a7f95b2824636749487bba2bbbe"
FABRIC_ROOT = REPO / "artifacts/production-fabric"
FABRIC_LOADER = "0.20.1"
FABRIC_API = "0.170.1+26.4.1"
FABRIC_MAVEN = "https://maven.fabricmc.net/"
FABRIC_PROFILE_SHA256 = "f1584f648c8beba6409d19561a64696b9452a6f085383edaaaaf54d6ab714621"
FABRIC_LOADER_SHA256 = "d0c5a082e07410aaff9de7ab196aa6b4236002870f9ba3ad5c1260fcce5110ad"
FABRIC_API_SHA256 = "f12968c58ba86ada3840f3cab59db7e695974498b7aa85f7b8c759201a1f977b"


def verify(path: Path, expected: str, algorithm: str = "sha1") -> None:
    with path.open("rb") as stream:
        if hashlib.file_digest(stream, algorithm).hexdigest() != expected.lower():
            raise ValueError(f"Hash mismatch: {path}")


def fetch(path: Path, url: str, expected: str, algorithm: str = "sha1") -> None:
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


def install(java: Path) -> None:
    fetch(
        ROOT / "installer.jar",
        f"https://maven.neoforged.net/releases/net/neoforged/neoforge/{VERSION}/{NEO}-installer.jar",
        INSTALLER_SHA256,
        "sha256",
    )
    (CLIENT / "launcher_profiles.json").write_text('{"profiles":{}}\n', encoding="utf-8")
    env = os.environ.copy()
    for key in ("HOME", "APPDATA", "LOCALAPPDATA", "USERPROFILE"):
        env[key] = str(ROOT)
    for key in ("JAVA_TOOL_OPTIONS", "JDK_JAVA_OPTIONS", "_JAVA_OPTIONS"):
        env.pop(key, None)
    log, err = ROOT / "install.log", ROOT / "install.err"
    with log.open("wb") as stdout, err.open("wb") as stderr:
        result = subprocess.run(
            [java, "-Duser.home=.", "-jar", "installer.jar", "--installClient", "client"],
            cwd=ROOT, env=env, stdout=stdout, stderr=stderr,
        )
    if result.returncode:
        raise RuntimeError(f"NeoForge installation failed; see {log} and {err}")


def assets_root(index: dict) -> Path:
    props = REPO / "packages/agent-client/build/moddev/minecraft_assets.properties"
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


def fabric_profile(path: Path) -> dict:
    if not path.exists():
        url = f"https://meta.fabricmc.net/v2/versions/loader/{MC}/{FABRIC_LOADER}/profile/json"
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
            verify(temp, FABRIC_PROFILE_SHA256, "sha256")
            temp.replace(path)
    verify(path, FABRIC_PROFILE_SHA256, "sha256")
    return json.loads(path.read_bytes())


def prepare_fabric(system: str) -> None:
    client = FABRIC_ROOT / "client"
    libraries = client / "libraries"
    vanilla = client / "versions" / MC / f"{MC}.json"
    fetch(vanilla, f"https://piston-meta.mojang.com/v1/packages/{BASE_SHA1}/{MC}.json", BASE_SHA1)
    base = json.loads(vanilla.read_bytes())
    loader = fabric_profile(client / "versions" / f"fabric-loader-{FABRIC_LOADER}-{MC}.json")
    jar = vanilla.with_suffix(".jar")
    game = base["downloads"]["client"]
    api = f"net/fabricmc/fabric-api/fabric-api/{FABRIC_API}/fabric-api-{FABRIC_API}.jar"
    downloads = [(jar, game["url"], game["sha1"], "sha1"),
                 (libraries / api, FABRIC_MAVEN + api, FABRIC_API_SHA256, "sha256")]
    paths = []
    for lib in loader["libraries"]:
        group, name, version = lib["name"].split(":")
        relative = f"{group.replace('.', '/')}/{name}/{version}/{name}-{version}.jar"
        checksum = FABRIC_LOADER_SHA256 if name == "fabric-loader" else lib["sha256"]
        downloads.append((libraries / relative, lib["url"] + relative, checksum, "sha256"))
        paths.append((libraries / relative).as_posix())
    for lib in base["libraries"]:
        if compatible(lib, system):
            artifact = lib["downloads"]["artifact"]
            path = libraries / artifact["path"]
            downloads.append((path, artifact["url"], artifact["sha1"], "sha1"))
            paths.append(path.as_posix())
    with ThreadPoolExecutor(max_workers=6) as pool:
        for job in [pool.submit(fetch, *entry) for entry in downloads]:
            job.result()
    log_config = FABRIC_ROOT / "log4j2.xml"
    shutil.copyfile(REPO / "packages/fabric/log4j2.xml", log_config)
    jvm = [*loader["arguments"]["jvm"], f"-Dlog4j.configurationFile={log_config.as_uri()}",
           f"-Dfabric.addMods={(libraries / api).as_posix()}"]
    write_launch(FABRIC_ROOT, base["assetIndex"], loader, paths, jar, jvm, loader["id"])


def prepare(java: Path, system: str) -> None:
    CLIENT.mkdir(parents=True, exist_ok=True)
    vanilla = CLIENT / "versions" / MC / f"{MC}.json"
    jar = vanilla.with_suffix(".jar")
    profile = CLIENT / "versions" / NEO / f"{NEO}.json"
    if not profile.exists():
        install(java)
    verify(vanilla, BASE_SHA1)
    verify(profile, PROFILE_SHA1)
    base = json.loads(vanilla.read_bytes())
    loader = json.loads(profile.read_bytes())
    verify(jar, base["downloads"]["client"]["sha1"])
    for artifact, suffix in (("minecraft-client-patched", ""), ("neoforge", "-universal")):
        folder = LIBRARIES / "net/neoforged" / artifact / VERSION
        if not (folder / f"{artifact}-{VERSION}{suffix}.jar").is_file():
            raise ValueError(f"Missing installed {artifact}")

    paths = []
    for lib in loader["libraries"] + base["libraries"]:
        if compatible(lib, system):
            download = lib["downloads"]["artifact"]
            path = LIBRARIES / download["path"]
            fetch(path, download.get("url", ""), download["sha1"])
            paths.append(path.as_posix())
    jvm = [arg.replace("${library_directory}", LIBRARIES.as_posix()) for arg in loader["arguments"]["jvm"]]
    write_launch(ROOT, base["assetIndex"], loader, paths, jar, jvm, NEO)


def write_launch(root: Path, index: dict, loader: dict, paths: list[str], jar: Path,
                 jvm: list[str], version: str) -> None:
    assets = assets_root(index)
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
    output = root / "client.args"
    output.write_text("".join(json.dumps(arg, ensure_ascii=False) + "\n" for arg in launch), encoding="utf-8")
    print(f"Prepared {output} for {loader['mainClass']}")


def main() -> None:
    parser = argparse.ArgumentParser(description="Prepare a verified NeoForge or Fabric production client without launching Minecraft.")
    parser.add_argument("--loader", choices=("neoforge", "fabric"), default="neoforge")
    parser.add_argument("--java", default="java", help="Java 25 executable (default: java on PATH)")
    args = parser.parse_args()
    system = platform.system().lower()
    if system not in ("windows", "linux") or platform.machine().lower() not in ("amd64", "x86_64"):
        parser.error("Windows or Linux x64 is required")
    executable = shutil.which(args.java)
    if not executable:
        parser.error(f"Java executable not found: {args.java}")
    java = Path(executable).absolute()
    version = subprocess.run([java, "-version"], stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    if version.returncode or not re.search(rb'version "25[."]', version.stdout):
        parser.error("Java 25 is required")
    if args.loader == "fabric":
        prepare_fabric(system)
    else:
        prepare(java, system)


if __name__ == "__main__":
    try:
        main()
    except (OSError, RuntimeError, ValueError, KeyError) as error:
        sys.exit(str(error))
