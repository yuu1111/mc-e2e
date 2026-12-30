import argparse
import platform
import re
import shutil
import subprocess
import sys
from pathlib import Path

from . import releases
from .fabric import prepare_fabric
from .forge import prepare_forge_client, prepare_forge_server


def main() -> None:
    parser = argparse.ArgumentParser(description="Prepare a verified NeoForge, Forge or Fabric production client or server without launching Minecraft.")
    parser.add_argument("--loader", choices=("neoforge", "forge", "fabric"))
    supported = releases.releases()
    parser.add_argument("--minecraft", choices=supported, default=releases.CURRENT.minecraft)
    parser.add_argument("--java", default="java", help="Java executable for the selected Minecraft release")
    parser.add_argument("--server", action="store_true", help="Prepare server.args instead of client.args")
    args = parser.parse_args()
    release = supported[args.minecraft]
    if args.loader and args.loader not in release.loaders:
        parser.error(f"Unsupported loader {args.loader} for Minecraft {release.minecraft}")
    system = platform.system().lower()
    if system not in ("windows", "linux") or platform.machine().lower() not in ("amd64", "x86_64"):
        parser.error("Windows or Linux x64 is required")
    executable = shutil.which(args.java)
    if not executable:
        parser.error(f"Java executable not found: {args.java}")
    java = Path(executable).absolute()
    version = subprocess.run([java, "-version"], stdout=subprocess.PIPE, stderr=subprocess.STDOUT, check=False)
    major = "1[.]8" if release.java == 8 else str(release.java)
    if version.returncode or not re.search(rf'version "{major}[."]'.encode(), version.stdout):
        parser.error(f"Java {release.java} is required for Minecraft {release.minecraft}")
    if args.loader == "fabric":
        prepare_fabric(system, release, args.server)
    elif args.server:
        prepare_forge_server(java, system, release)
    else:
        prepare_forge_client(java, system, release)


if __name__ == "__main__":
    try:
        main()
    except (OSError, RuntimeError, ValueError, KeyError) as error:
        sys.exit(str(error))
