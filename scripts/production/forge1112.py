import hashlib
import json
import shutil
import urllib.request
from pathlib import Path
from zipfile import ZipFile

from . import releases
from .common import fetch, verify
from .releases import VERSIONS, Release

TWEAKER = "io.github.yuu1111.mcmultiver.v1_11_2.launcher.Forge1112MixinTweaker"
LOG_CONFIG_SHA1 = "4bb89a97a66f350bc9f73b3ca8509632682aea2e"

# The Forge 13 profile omits checksums for these entries, so it cannot verify them alone.
LIBRARY_SHA1 = {
    "net.minecraft:launchwrapper:1.12": "111e7bea9c968cdb3d06ef4632bf7ff0824d0f36",
    "org.ow2.asm:asm-all:5.0.3": "4333508b8dd8ee72aa4e39afa713b3a74579b773",
    "org.scala-lang.plugins:scala-continuations-library_2.11:1.0.2": "0e517c53a7e9acd6b1668c5a35eccbaa3bab9aac",
    "org.scala-lang.plugins:scala-continuations-plugin_2.11.1:1.0.2": "f361a3283452c57fa30c1ee69448995de23c60f7",
    "lzma:lzma:0.0.1": "521616dc7487b42bef0e803bd2fa3faf668101d7",
    "net.sf.jopt-simple:jopt-simple:4.6": "306816fb57cf94f108a43c95731b08934dcae15c",
    "java3d:vecmath:1.5.2": "79846ba34cbd89e2422d74d53752f993dcc2ccaf",
    "net.sf.trove4j:trove4j:3.0.3": "42ccaf4761f0dfdfa805c9e340d99a755907e2dd",
}


def launcher_classpath() -> list[str]:
    directory = releases.MULTIVER / "packages" / VERSIONS["1.11.2.forgeAdapter"] / "build/libs"
    launcher = directory / "forge1112-launcher.jar"
    for jar in (launcher, directory / "forge1112-engine.jar"):
        if not jar.is_file():
            raise ValueError(f"Missing Forge adapter: {jar}")
    for name in ("mixin-0.8.5.jar", "asm-debug-all-5.2.jar", "guava-21.0.jar"):
        verify(directory / name, VERSIONS[f"1.11.2.sha256.{name}"], "sha256")
    return [launcher.as_posix()]


def jvm_args(root: Path, side: str) -> list[str]:
    # The vanilla client XML emits XML events instead of the text markers consumed by the runner.
    config = root / "log4j2_17-111.xml"
    fetch(config, f"https://launcher.mojang.com/v1/objects/{LOG_CONFIG_SHA1}/{config.name}", LOG_CONFIG_SHA1)
    return [f"-Dmcmultiver.side={side}", f"-Dlog4j.configurationFile={config.as_uri()}"]


def install(installer: Path, release: Release, root: Path, side: str, base: dict) -> tuple[dict, Path, Path]:
    with ZipFile(installer) as archive:
        raw = archive.read("install_profile.json")
        if hashlib.sha1(raw).hexdigest() != release.profile_sha1:
            raise ValueError(f"Hash mismatch: {installer}!install_profile.json")
        profile = json.loads(raw)
        setup, loader = profile["install"], profile["versionInfo"]
        if setup["path"] != ":".join(release.module) or loader["id"] != release.forge_profile:
            raise ValueError(f"Unexpected Forge profile: {installer}")
        universal = archive.read(setup["filePath"])

    target = root / side
    # Only the server may resolve the manifest Class-Path relative to its libraries directory.
    directory = target if side == "server" else target / "libraries" / release.group_path / "forge" / release.forge_version
    directory.mkdir(parents=True, exist_ok=True)
    forge = directory / f"forge-{release.forge_version}-universal.jar"
    if not forge.exists():
        forge.write_bytes(universal)
    verify(forge, hashlib.sha1(universal).hexdigest())
    game = (target / f"minecraft_server.{release.minecraft}.jar" if side == "server" else
            target / "versions" / release.minecraft / f"{release.minecraft}.jar")
    download = base["downloads"][side]
    fetch(game, download["url"], download["sha1"])

    libraries = []
    for lib in loader["libraries"]:
        name = lib["name"]
        if name == setup["path"] or not lib.get(side + "req", side == "client"):
            continue
        group, artifact, version = name.split(":")
        path = f"{group.replace('.', '/')}/{artifact}/{version}/{artifact}-{version}.jar"
        sha1 = lib["checksums"][0] if lib.get("checksums") else LIBRARY_SHA1[name]
        url = lib.get("url", "https://libraries.minecraft.net/") + path
        request = urllib.request.Request(url, headers={"User-Agent": "mc-e2e/1.0 (+https://github.com/yuu1111/mc-e2e)"})
        if side == "server":
            source = root / "client/libraries" / path
            destination = target / "libraries" / path
            if source.is_file() and not destination.exists() and lib.get("clientreq", True):
                verify(source, sha1)
                destination.parent.mkdir(parents=True, exist_ok=True)
                shutil.copyfile(source, destination)
            fetch(destination, request, sha1)
        else:
            libraries.append({"name": name, "downloads": {"artifact": {"path": path, "sha1": sha1, "url": request}}})
    loader["libraries"] = libraries
    return loader, forge, game
