import argparse
import hashlib
import json
import shutil
import sys
from pathlib import Path
from tempfile import TemporaryDirectory
from urllib.request import Request, urlopen

USER_AGENT = "yuu1111/mc-e2e (https://github.com/yuu1111/mc-e2e)"
ARTIFACTS = Path(__file__).resolve().parents[1] / "artifacts"
MODS = (
    (
        "dxwMsmOi", "jei-26.4.1-neoforge-32.5.0.18.jar",
        "ae5669105d44e05e694433035717cbc97b38c80b6c3d5a01b141fb9a8fef06fc",
    ),
    (
        "AAe7Bgtb", "Mekanism-26.4.1-10.8.0.89.jar",
        "bb24c3d0161b71c16dc74879093edf32034a54d0b23d110e9c571d2ae98a788d",
    ),
    (
        "kfdIZlNI", "mezz_config-26.4.1-neoforge-0.7.6-standalone.jar",
        "28bf391066c7a8f7ee14da007f3022d33f1f4425934c5a720c17b97dd6fbaedf",
    ),
    (
        "8dIqO7e8", "client/mezz_config_gui-26.4.1-neoforge-mc26.4.1-0.6.8.jar",
        "8c1faa77411afc1345d25a30c095444d9d5e16a41ca7a2bf2993cf16fd78925a",
    ),
)


FABRIC_MODS = (
    (
        "oP5LtnbM", "client/mezz_config_gui-26.4.1-fabric-mc26.4.1-0.6.8.jar",
        "35be023728251b1908db191ba0ef47504d56c07060484807f8fef27e455af0d7",
    ),
    (
        "91ezNmj9", "jei-26.4.1-fabric-32.5.0.18.jar",
        "14f274c59977b786a181492bb1206604e45d1ad00cabfbafd982d0b859594f66",
    ),
    (
        "KqcEYBc0", "mezz_config-26.4.1-fabric-0.7.6.jar",
        "6b3c11ea83df96c6bcceca4e5cf08e4e57da77d1a1759c55f772fd5208b15243",
    ),
)


def request(url: str):
    return urlopen(Request(url, headers={"User-Agent": USER_AGENT}), timeout=60)


def verify(path: Path, expected: str) -> None:
    with path.open("rb") as file:
        if hashlib.file_digest(file, "sha256").hexdigest() != expected:
            raise ValueError(f"SHA256 mismatch: {path}")


def fetch_mod(version_id: str, path: Path, sha256: str) -> None:
    if path.exists():
        verify(path, sha256)
        print(f"Verified {path.name}")
        return

    with request(f"https://api.modrinth.com/v2/version/{version_id}") as response:
        version = json.load(response)
    urls = [f["url"] for f in version["files"] if f["filename"] == path.name]
    if (
        version["id"] != version_id
        or len(urls) != 1
        or not urls[0].startswith("https://cdn.modrinth.com/")
    ):
        raise ValueError(f"Unexpected Modrinth response for {version_id} ({path.name})")

    path.parent.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(dir=path.parent) as temp:
        download = Path(temp) / path.name
        with request(urls[0]) as response, download.open("wb") as file:
            shutil.copyfileobj(response, file)
        verify(download, sha256)
        # rename() can overwrite a concurrently created destination on POSIX.
        path.hardlink_to(download)
    print(f"Downloaded and verified {path.name}")


def main() -> None:
    parser = argparse.ArgumentParser(description="Fetch and verify pinned Modrinth mods.")
    parser.add_argument("--mods-dir", type=Path)
    parser.add_argument("--loader", choices=("neoforge", "fabric"), default="neoforge")
    args = parser.parse_args()
    fabric = args.loader == "fabric"
    directory = args.mods_dir or ARTIFACTS / ("mods-fabric" if fabric else "mods20")
    for version_id, filename, sha256 in (FABRIC_MODS if fabric else MODS):
        fetch_mod(version_id, directory / filename, sha256)


if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError, KeyError) as error:
        sys.exit(str(error))
