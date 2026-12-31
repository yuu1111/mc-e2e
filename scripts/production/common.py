import hashlib
import json
import os
import re
import shutil
import tempfile
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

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


def mojang_assets(index: dict, cache: Path) -> Path:
    launcher = Path(os.environ.get("APPDATA", Path.home())) / ".minecraft/assets"
    relative = Path("indexes", f"{index['id']}.json")
    local = (launcher / relative).is_file()
    if local:
        verify(launcher / relative, index["sha1"])
    else:
        fetch(cache / relative, index["url"], index["sha1"])
    source = (launcher if local else cache) / relative
    objects = {item["hash"] for item in json.loads(source.read_bytes())["objects"].values()}
    paths = {f"{key[:2]}/{key}": key for key in objects}
    if local and all((launcher / "objects" / name).is_file() for name in paths):
        for name, key in paths.items():
            verify(launcher / "objects" / name, key)
        return launcher
    if local:
        fetch(cache / relative, index["url"], index["sha1"])
    with ThreadPoolExecutor(max_workers=6) as pool:
        jobs = [pool.submit(fetch, cache / "objects" / name,
                            f"https://resources.download.minecraft.net/{name}", key) for name, key in paths.items()]
        for job in jobs:
            job.result()
    return cache


def assets_root(index: dict, release: Release) -> Path:
    project = release.forge_build_directory
    if release.minecraft in ("1.11.2", "1.12.2", "1.13.2", "1.14.4", "1.15.2", "1.16.5"):
        return mojang_assets(index, project.parent / "assets")
    props = project / "moddev/minecraft_assets.properties"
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
        classifier = lib.get("natives", {}).get(system)
        if "artifact" in lib["downloads"] or not classifier:
            yield lib["downloads"]["artifact"]
        if classifier:
            yield lib["downloads"]["classifiers"][classifier]


def game_manifest(root: Path, release: Release) -> dict:
    path = root / "manifests" / f"{release.base_sha1}.json"
    url = f"https://piston-meta.mojang.com/v1/packages/{release.base_sha1}/{release.minecraft}.json"
    fetch(path, url, release.base_sha1)
    return json.loads(path.read_bytes())


def native_access(release: Release) -> list[str]:
    return ["--enable-native-access=ALL-UNNAMED"] if release.java >= 17 else []


def write_server(root: Path, args: list[str], release: Release) -> None:
    write_args(root / "server.args", ["-Xmx4G", "-Duser.home=.", *native_access(release), *args])


def write_launch(root: Path, index: dict, loader: dict, paths: list[str], jar: Path,
                 jvm: list[str], version: str, release: Release, natives: str = "./natives/java") -> None:
    assets = assets_root(index, release)
    paths.append(jar.as_posix())
    classpath = os.pathsep.join(dict.fromkeys(paths))
    launch = [
        "-Xmx4G", "-Duser.home=.", "-XX:StackShadowPages=32", *native_access(release),
        *(["--add-exports", "java.base/jdk.internal.misc=ALL-UNNAMED"] if release.java >= 9 else []),
        f"-Djava.library.path={natives}", "-Djna.tmpdir=./natives/jna",
        "-Dorg.lwjgl.system.SharedLibraryExtractPath=./natives/lwjgl", "-Dio.netty.native.workdir=./natives/netty",
        *jvm, "-cp", classpath, loader["mainClass"],
        "--username", "Mce2eDev", "--uuid", "00000000-0000-4000-8000-000000000009", "--accessToken", "0",
        "--version", version, "--versionType", loader["arguments"].get("versionType", "release"), "--gameDir", ".",
        "--assetsDir", assets.as_posix(), "--assetIndex", index["id"],
        *loader["arguments"]["game"],
    ]
    write_args(root / "client.args", launch)


def write_args(output: Path, launch: list[str]) -> None:
    output.write_text("".join(json.dumps(arg, ensure_ascii=False) + "\n" for arg in launch), encoding="utf-8")
    print(f"Prepared {output}")
