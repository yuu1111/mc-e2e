"""Exercise the Java 17 bridges with the real CLI and a fresh world per session."""

import argparse
import importlib
import json
import os
import subprocess
import uuid
from pathlib import Path


def check(mc, loader, mode, runner, saved_fixture=None):
    run_id = f"drive-{mc}-{loader}-{mode}-{uuid.uuid4().hex}".replace(".", "-")
    env = dict(os.environ, MCE2E_MINECRAFT=mc)
    java = Path(env["JAVA_HOME"], "bin", "java.exe" if os.name == "nt" else "java")

    def drive(*args):
        reply = subprocess.run([java, "-jar", runner, "drive", *args, "--run-id", run_id, "--json"],
                               env=env, stdout=subprocess.PIPE, check=False)
        result = json.loads(reply.stdout)
        if reply.returncode or not result["ok"]:
            raise RuntimeError(f"{run_id} {args}: {result}")
        return result["data"]

    title = mode == "title"
    server = "integrated" if title else mode
    fixture = [] if title else ["--fixture", saved_fixture or "packages/scenario/fixtures/gameplay.json"]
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
            block = drive("observe", "--target", "block", "--x", "0", "--y", "100", "--z", "2")
            if block["block"] != "minecraft:gold_block":
                raise RuntimeError(f"Unexpected block: {block}")
    finally:
        stop = drive("stop")
        if not stop["clientQuitRequested"] or stop["serverStopRequested"] != (server == "dedicated"):
            raise RuntimeError(f"Unexpected shutdown: {stop}")
    print(f"PASS {run_id}", flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    bridges = importlib.import_module("prepare-production").BRIDGES.values()
    versions = {release.minecraft: release for release in bridges}
    mc = os.environ.get("MCE2E_MINECRAFT", "1.20.1")
    if mc not in versions:
        parser.error(f"Unsupported bridge: {mc}")
    parser.add_argument("--loader", required=True, choices=versions[mc].loaders)
    parser.add_argument("--mode", choices=("title", "integrated", "dedicated"))
    parser.add_argument("--saved-fixture")
    args = parser.parse_args()
    if args.saved_fixture and args.mode != "integrated":
        parser.error("--saved-fixture requires --mode integrated")
    jar, = Path("packages/runner-cli/build/libs").glob("runner-cli-*-all.jar")
    for mode in ([args.mode] if args.mode else ["title", "integrated", "dedicated"]):
        check(mc, args.loader, mode, jar, args.saved_fixture)
