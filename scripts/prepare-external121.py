import argparse
import runpy
import sys
from pathlib import Path

MODS = {
    "neoforge": (
        ("Eynzc0hl", "jei-1.21.1-neoforge-19.76.1.484.jar",
         "792672a26e6f301916d2e234ca90311a3d9bc4ca2681fb2e4b967b07a97f0554"),
        ("SRjy4ICI", "mezz_config-1.21.1-neoforge-0.7.6-standalone.jar",
         "f84cc83e968e7b7afd024eff0d2281249a81c0d7940554f3499188648f92d5b5"),
        ("FySlQ9qE", "Mekanism-1.21.1-10.7.20.86.jar",
         "b0d02064d44af822a25df3c95a9bef976ce31594f1cbc030e8e923dbaf544af0"),
    ),
    "fabric": (
        ("VCxABAyw", "jei-1.21.1-fabric-19.76.1.484.jar",
         "5d39ca877a54e5dc647faa8482bdd4270fc6de3038a71e46f6ca71ff3cebacff"),
        ("PX8ilsBA", "mezz_config-1.21.1-fabric-0.7.6.jar",
         "0cc46cf212c4162d5fc6f9bbdd96df60ec11d5cae559fc6886570cadccb907f6"),
    ),
}


def main() -> None:
    parser = argparse.ArgumentParser(description="Verify or download the Minecraft 1.21.1 external scenario mods.")
    parser.add_argument("--loader", choices=MODS)
    args = parser.parse_args()
    fetch = runpy.run_path(str(Path(__file__).with_name("fetch-mods.py")))
    for loader in ([args.loader] if args.loader else MODS):
        directory = fetch["ARTIFACTS"] / "mods-1.21.1" / loader
        for version, name, digest in MODS[loader]:
            fetch["fetch_mod"](version, directory / name, digest)
        print(f"{loader}: MCE2E_MODS_DIR={directory}")


if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError, KeyError) as error:
        sys.exit(str(error))
