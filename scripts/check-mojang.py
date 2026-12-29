import argparse
import difflib
import importlib
import json
import re
import sys
import tempfile
import urllib.request
from http.client import HTTPException
from pathlib import Path

production = importlib.import_module("prepare-production")
INDEX = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"


def metadata(root, release):
    data = production.game_manifest(root, release)
    if data["id"] != release.minecraft:
        raise ValueError(f"Expected Minecraft {release.minecraft}, got {data['id']!r}")
    libraries = data["libraries"]
    assets = data["assetIndex"]
    downloads = data["downloads"]
    if not isinstance(libraries, list) or not assets["id"]:
        raise ValueError(f"Invalid libraries or assetIndex for {release.minecraft}")
    for artifact in (assets, downloads["client"], downloads["server"],
                     *(lib["downloads"]["artifact"] for lib in libraries)):
        if not re.fullmatch("[0-9a-f]{40}", artifact["sha1"]):
            raise ValueError(f"Invalid artifact SHA-1 for {release.minecraft}")
    return data


def report(label, before, after):
    if before == after:
        print(f"  {label}: unchanged")
        return
    print(f"  {label}:")
    old, new = ([json.dumps(item, sort_keys=True) for item in items] for items in (before, after))
    for line in difflib.unified_diff(old, new, "pinned", "published", n=0, lineterm=""):
        print(f"    {line}")


def check(root, release, versions):
    mc = release.minecraft
    entries = [item for item in versions if item["id"] == mc]
    if len(entries) != 1:
        raise ValueError(f"Expected one entry for {mc} in {INDEX}, found {len(entries)}")
    sha1 = entries[0]["sha1"]
    if not re.fullmatch("[0-9a-f]{40}", sha1):
        raise ValueError(f"Invalid manifest SHA-1 for {mc}")
    before = metadata(root, release)
    if release.base_sha1 == sha1:
        print(f"Minecraft {mc}: verified {sha1}")
        return False
    after = metadata(root, release._replace(base_sha1=sha1))
    print(f"WARNING: Minecraft {mc} base_sha1: {release.base_sha1} -> {sha1}")
    report("assetIndex", [before["assetIndex"]], [after["assetIndex"]])
    report("libraries", before["libraries"], after["libraries"])
    for side in ("client", "server"):
        report(f"downloads.{side}", [before["downloads"][side]], [after["downloads"][side]])
    print("  Review both manifests. Only after approval, manually change base_sha1 in",
          "scripts/prepare-production.py and verify both loaders with scripts/ci.py --track",
          next((track for track, item in production.BRIDGES.items() if item.minecraft == mc), "main"))
    return True


def main():
    parser = argparse.ArgumentParser(description="Check pinned Minecraft manifests without updating them.")
    releases = production.releases()
    parser.add_argument("--minecraft", choices=releases, nargs="+", default=list(releases))
    parser.add_argument("--warn-on-revision", action="store_true",
                        help="Continue with verified pins if Mojang published a revision")
    args = parser.parse_args()
    try:
        with urllib.request.urlopen(INDEX, timeout=30) as response:
            versions = json.load(response)["versions"]
        revised = False
        with tempfile.TemporaryDirectory() as directory:
            for mc in args.minecraft:
                revised |= check(Path(directory), releases[mc], versions)
        return 1 if revised and not args.warn_on_revision else 0
    except (OSError, HTTPException, ValueError, KeyError, TypeError) as error:
        print(f"Mojang metadata verification failed: {error}", file=sys.stderr)
        return 2


if __name__ == "__main__":
    sys.exit(main())
