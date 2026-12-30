import argparse
import os
import sys
import uuid

from scripts.external.fetch_mods import prepare

from .jei import JeiDrive, check_jei, check_persistence
from .mekanism import check_mekanism
from .session import ROOT


def main():
    parser = argparse.ArgumentParser(
        description="Drive JEI and Mekanism with the Minecraft runner CLI."
    )
    parser.add_argument(
        "--server", choices=("integrated", "dedicated"), default="integrated"
    )
    parser.add_argument(
        "--java", default="java", metavar="PATH", help="Java 25 executable"
    )
    parser.add_argument(
        "--check-persistence",
        action="store_true",
        help="Check JEI settings across a restart in English instead",
    )
    parser.add_argument("--loader", choices=("neoforge", "fabric"), default="neoforge")
    args = parser.parse_args()
    jars = list((ROOT / "build/packages/runner-cli/libs").glob("runner-cli-*-all.jar"))
    if len(jars) != 1:
        raise RuntimeError(f"Expected one runner-cli-*-all.jar, found {len(jars)}")
    try:
        mods = prepare("26.4.1", args.loader)
    except (ValueError, KeyError) as error:
        raise RuntimeError(str(error)) from error
    env = dict(os.environ, MCE2E_MINECRAFT="26.4.1", MCE2E_MODS_DIR=str(mods))
    if args.check_persistence:
        env["MCE2E_LANGUAGE"] = "en_us"
    drive = JeiDrive(args.java, jars[0], args.server, args.loader, env=env,
                     run_id=f"mods-{args.server}-{uuid.uuid4().hex}")
    if args.check_persistence:
        check_persistence(drive)
    else:
        with drive.session():
            check_jei(drive)
            if args.loader == "neoforge":
                check_mekanism(drive)


if __name__ == "__main__":
    try:
        main()
    except (RuntimeError, OSError) as exc:
        sys.exit(str(exc))
