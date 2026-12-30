import json
import os
import shutil
import tempfile
import urllib.parse
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

from . import releases
from .common import (
    client_artifacts,
    fetch,
    game_manifest,
    verify,
    write_launch,
    write_server,
)
from .releases import FABRIC_LOADER, FABRIC_MAVEN, Release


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
            checksum = releases.FABRIC_LOADER_SHA256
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
    shutil.copyfile(releases.REPO / "packages/loaders/fabric/log4j2.xml", log_config)
    jvm = [*loader["arguments"].get("jvm", []), f"-Dlog4j.configurationFile={log_config.as_uri()}",
           f"-Dfabric.addMods={(libraries / api).as_posix()}"]
    if release != releases.CURRENT:
        jvm.append("-Dfabric-api.gametest.command=true")
    if server:
        write_server(root, [*jvm, "-cp", os.pathsep.join([*paths, jar.as_posix()]),
                            loader["mainClass"], *loader["arguments"]["game"]], release)
    else:
        write_launch(root, base["assetIndex"], loader, paths, jar, jvm, loader["id"], release)
