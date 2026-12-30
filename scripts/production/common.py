import hashlib
import json
import os
import re
import shutil
import tempfile
import urllib.request
from pathlib import Path

from . import releases
from .releases import Release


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


def assets_root(index: dict, release: Release) -> Path:
    project = (releases.REPO / "packages/agents/agent-client" if release == releases.CURRENT else
               releases.REPO / ".multiver/legacy" / release.minecraft / release.forge_project)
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


def game_manifest(root: Path, release: Release) -> dict:
    # The installer follows mutable metadata even when the game version stays the same.
    path = root / "manifests" / f"{release.base_sha1}.json"
    url = f"https://piston-meta.mojang.com/v1/packages/{release.base_sha1}/{release.minecraft}.json"
    fetch(path, url, release.base_sha1)
    return json.loads(path.read_bytes())


def write_server(root: Path, args: list[str]) -> None:
    write_args(root / "server.args", ["-Xmx4G", "-Duser.home=.", "--enable-native-access=ALL-UNNAMED", *args])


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
