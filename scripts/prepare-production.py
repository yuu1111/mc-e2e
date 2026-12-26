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

    index = base["assetIndex"]
    assets = assets_root(index)
    paths = []
    for lib in loader["libraries"] + base["libraries"]:
        if compatible(lib, system):
            download = lib["downloads"]["artifact"]
            path = LIBRARIES / download["path"]
            fetch(path, download.get("url", ""), download["sha1"])
            paths.append(path.as_posix())
    paths.append(jar.as_posix())
    classpath = os.pathsep.join(dict.fromkeys(paths))
    jvm = [arg.replace("${library_directory}", LIBRARIES.as_posix()) for arg in loader["arguments"]["jvm"]]
    launch = [
        "-Xmx4G", "-Duser.home=.", "-XX:StackShadowPages=32", "--enable-native-access=ALL-UNNAMED",
        "--add-exports", "java.base/jdk.internal.misc=ALL-UNNAMED",
        "-Djava.library.path=./natives/java", "-Djna.tmpdir=./natives/jna",
        "-Dorg.lwjgl.system.SharedLibraryExtractPath=./natives/lwjgl", "-Dio.netty.native.workdir=./natives/netty",
        *jvm, "-cp", classpath, loader["mainClass"],
        "--username", "Mce2eDev", "--uuid", "00000000-0000-4000-8000-000000000009", "--accessToken", "0",
        "--version", NEO, "--versionType", "release", "--gameDir", ".",
        "--assetsDir", assets.as_posix(), "--assetIndex", index["id"],
        *loader["arguments"]["game"],
    ]
    output = ROOT / "client.args"
    output.write_text("".join(json.dumps(arg, ensure_ascii=False) + "\n" for arg in launch), encoding="utf-8")
    print(f"Prepared {output} for {loader['mainClass']}")


def main() -> None:
    parser = argparse.ArgumentParser(description="Prepare a verified NeoForge production client without launching Minecraft.")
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
    prepare(java, system)


if __name__ == "__main__":
    try:
        main()
    except (OSError, RuntimeError, ValueError, KeyError) as error:
        sys.exit(str(error))
