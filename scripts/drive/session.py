import json
import subprocess
import time
from contextlib import contextmanager
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
POSITION = ("--x", "0", "--y", "100", "--z", "2")


def check(condition, label):
    if not condition:
        raise RuntimeError(f"Unexpected result: {label}")
    print(f"PASS {label}", flush=True)


def invoke(command, run_id, verb, *args, env=None):
    result = subprocess.run(
        [*command, verb, *map(str, args), "--run-id", run_id, "--json"],
        cwd=ROOT,
        env=env,
        check=False,
        stdout=subprocess.PIPE,
    )
    try:
        reply = json.loads(result.stdout)
    except ValueError as exc:
        raise RuntimeError(
            f"{verb}: invalid JSON (exit {result.returncode})"
        ) from exc
    if result.returncode or not reply.get("ok"):
        message = (reply.get("error") or {}).get("message", f"exit {result.returncode}")
        raise RuntimeError(f"{verb}: {message}")
    return reply["data"]


class Drive:
    def __init__(self, java, jar, server, loader, *, env, run_id):
        self.command = [java, "-jar", jar, "drive"]
        self.loader = loader
        self.server = server
        self.env = env
        self.run_id = run_id

    def __call__(self, verb, *args):
        return invoke(self.command, self.run_id, verb, *args, env=self.env)

    @contextmanager
    def session(self, config_from=None):
        extra = ()
        if config_from:
            self.run_id = f"{config_from}-restart"
            extra = ("--config-from", config_from)
        self(
            "start",
            "--headless",
            "--loader",
            self.loader,
            "--server",
            self.server,
            "--fixture",
            "packages/scenario/worlds/definitions/gameplay.json",
            *extra,
        )
        try:
            yield self.run_id
        finally:
            self("stop")

    def key(self, key, *args):
        return self("key", "--key", key, *args)

    def click(self, sprite):
        self(
            "infer", "--op", "click", "--kind", "sprite", "--sprite", sprite, "--center"
        )

    def hover(self, item):
        self("infer", "--op", "hover", "--center", "--kind", "item", "--item", item)

    def wait_sync(self, expected, *, hand=False):
        deadline = time.monotonic() + 15
        while time.monotonic() < deadline:
            if hand:
                if self("observe", "--target", "hand").get("item") == expected:
                    return
            elif (
                self("observe", "--target", "block", *POSITION).get("block") == expected
            ):
                return
        raise TimeoutError(f"Client did not receive {expected}")

    def open_chest(self):
        self("command", "--command", "setblock 0 100 2 minecraft:chest")
        self.wait_sync("minecraft:chest")
        self("interact", "--target", "block", *POSITION)
        self("wait", "--frames", "4")
        self("infer", "--label-key", "container.chest")

    def move_stack(self, item):
        for owner, flag in (("player", "--item"), ("menu", "--accepts")):
            slot = ("--kind", "slot", "--inventory", owner, flag, item)
            self("infer", "--op", "hover", *slot)
            self("wait", "--frames", "3")
            check(self("infer", *slot)["element"]["hovered"], f"hover {owner} {item}")
            self("infer", "--op", "click", *slot)
