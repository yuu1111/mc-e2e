"""Exercise Minecraft releases without native GameTest packs with the real CLI and a fresh or saved world."""

import argparse
import os
import uuid
from pathlib import Path

from scripts.drive.session import POSITION, Drive
from scripts.production import releases as production

ROOT = Path(__file__).resolve().parents[2]
MODES = ("title", "integrated", "dedicated")


def check(mc, loader, mode, runner, saved_fixture=None):
    title = mode == "title"
    server = "integrated" if title else mode
    java = Path(os.environ["JAVA_HOME"], "bin", "java.exe" if os.name == "nt" else "java")
    run_id = f"drive-{mc}-{loader}-{mode}-{uuid.uuid4().hex}".replace(".", "-")
    drive = Drive(java, runner, server, loader, env=dict(os.environ, MCE2E_MINECRAFT=mc), run_id=run_id)
    fixture = [] if title else ["--fixture", saved_fixture or "packages/scenario/worlds/definitions/gameplay.json"]
    info = drive("start", "--loader", loader, "--server", server, "--headless", *fixture)
    try:
        if not info["headless"] or info["loader"] != loader or info["serverMode"] != server:
            raise RuntimeError(f"Unexpected launch: {info}")
        if title:
            drive("wait", "--client", '{"screen":"TitleScreen","overlay":null,"titleFadeComplete":true}',
                  "--timeout-ms", "60000")
            drive("click", "--label-key", "menu.options")
            drive("wait", "--client", '{"screen":"OptionsScreen"}')
        else:
            state = drive("state")
            if not state["inWorld"] or state["integratedServer"] != (server == "integrated"):
                raise RuntimeError(f"Unexpected world: {state}")
            server_state = drive("state", "--side", "server")
            if len(server_state["players"]) != 1:
                raise RuntimeError("Expected one connected player")
            if saved_fixture and server_state["seed"] != 1234567890:
                raise RuntimeError(f"Unexpected saved seed: {server_state['seed']}")
            recipe = drive("read", "--target", "recipe", "--recipe", "minecraft:stick")
            if recipe["state"]["recipes"][0]["result"] != {"item": "minecraft:stick", "count": 4}:
                raise RuntimeError(f"Unexpected stick recipe: {recipe}")
            if not saved_fixture:
                drive("command", "--command", "setblock 0 100 2 minecraft:gold_block")
            block = drive("observe", "--target", "block", *POSITION)
            if block["block"] != "minecraft:gold_block":
                raise RuntimeError(f"Unexpected block: {block}")
    finally:
        stop = drive("stop")
        if not stop["clientQuitRequested"] or stop["serverStopRequested"] != (server == "dedicated"):
            raise RuntimeError(f"Unexpected shutdown: {stop}")
    print(f"PASS {run_id}", flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    versions = production.CLASSIC_RELEASES
    parser.add_argument("--minecraft", choices=versions, default=os.environ.get("MCE2E_MINECRAFT", "1.20.1"))
    parser.add_argument("--loader", required=True)
    parser.add_argument("--mode", choices=MODES)
    parser.add_argument("--saved-fixture")
    args = parser.parse_args()
    if args.minecraft not in versions:
        parser.error(f"Unsupported drive release: {args.minecraft}")
    if args.loader not in versions[args.minecraft].loaders:
        parser.error(f"Unsupported loader for {args.minecraft}: {args.loader}")
    if args.saved_fixture and args.mode != "integrated":
        parser.error("--saved-fixture requires --mode integrated")
    jar, = (ROOT / "build/packages/runner-cli/libs").glob("runner-cli-*-all.jar")
    for mode in ([args.mode] if args.mode else MODES):
        check(args.minecraft, args.loader, mode, jar, args.saved_fixture)


if __name__ == "__main__":
    main()
