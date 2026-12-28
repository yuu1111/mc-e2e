import argparse
import json
import os
import re
import subprocess
import sys
import time
import uuid
from contextlib import contextmanager
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
POSITION = ("--x", "0", "--y", "100", "--z", "2")
CHAMBER = "mekanism:enrichment_chamber"
CONFIG = "mezz_config_gui.config.screen.search"
NEXT = "jei:icons/arrow_next_v2"
PICK = "minecraft:diamond_pickaxe"
STICK = "minecraft:stick"
LOG = "minecraft:oak_log"


def check(condition, label):
    if not condition:
        raise RuntimeError(f"Unexpected result: {label}")
    print(f"PASS {label}", flush=True)


class Drive:
    def __init__(self, java, jar, server, persistence, loader):
        self.command = [java, "-jar", jar, "drive"]
        self.loader = loader
        mods = "artifacts/mods-fabric" if loader == "fabric" else "artifacts/mods20"
        self.env = dict(os.environ, MCE2E_MODS_DIR=mods)
        if persistence:
            self.env["MCE2E_LANGUAGE"] = "en_us"
        self.server = server
        self.run_id = f"mods-{server}-{uuid.uuid4().hex}"

    def __call__(self, verb, *args):
        result = subprocess.run(
            [*self.command, verb, *args, "--run-id", self.run_id, "--json"],
            cwd=ROOT,
            env=self.env,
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
            message = reply.get("error", {}).get("message", f"exit {result.returncode}")
            raise RuntimeError(f"{verb}: {message}")
        return reply["data"]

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
            "packages/scenario/fixtures/gameplay.json",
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

    def search(self, text, *, clear=False):
        edit = ("--op", "click", "--kind", "edit", "--center")
        if clear:
            self("infer", *edit)
            self.key("a", "--modifiers", '["ctrl"]')
            self.key("backspace")
            self.key("escape")
        self("infer", *edit)
        self.key("type", "--text", text)
        self("infer", "--kind", "text", "--text", text)
        self.key("escape")
        check(not self("infer", "--kind", "edit")["element"]["focused"], text)

    def check_items(self, expected, item=None):
        selector = ("--item", item) if item else ()
        result = self("infer", "--kind", "item", "--all", *selector)
        check(
            not result["drawTruncated"] and result["matches"] == expected,
            f"items {expected} {item or ''}".rstrip(),
        )

    def pages(self, number):
        return self("infer", "--kind", "text", "--page", str(number))["element"][
            "pages"
        ]

    def wait_sync(self, expected):
        deadline = time.monotonic() + 15
        while time.monotonic() < deadline:
            if expected == "hand":
                if self("observe", "--target", "hand").get("item") == CHAMBER:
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

    def open_config(self):
        for _ in range(2):
            self.click("jei:icons/config_button")
            self("wait", "--frames", "3")
        self("infer", "--label-key", CONFIG)

    def move_stack(self, item):
        for owner, flag in (("player", "--item"), ("menu", "--accepts")):
            slot = ("--kind", "slot", "--inventory", owner, flag, item)
            self("infer", "--op", "hover", *slot)
            self("wait", "--frames", "3")
            check(self("infer", *slot)["element"]["hovered"], f"hover {owner} {item}")
            self("infer", "--op", "click", *slot)

    def wait_machine(self, condition):
        deadline = time.monotonic() + 30
        while True:
            nbt = self("inspect", *POSITION)
            state = nbt["state"]
            if nbt["truncated"] or nbt["source"] != "nbt" or state.get("id") != CHAMBER:
                raise RuntimeError("Missing machine NBT")
            if condition(state):
                return state
            if time.monotonic() >= deadline:
                raise TimeoutError(
                    f"Machine timeout: progress={state.get('progress')}, control={state.get('control_type')}"
                )


def check_persistence(drive):
    with drive.session() as original:
        drive.open_chest()
        drive("infer", "--kind", "item", "--item", LOG)
        drive.open_config()
        drive(
            "text",
            "--label-key",
            CONFIG,
            "--text",
            "Hide Ingredients When Not Searching",
        )
        drive("wait", "--frames", "3")
        drive.click("mezz_config:checkbox")
        drive.key("escape")
        drive.check_items(0)

    ini = ROOT / "profile/drive" / original / "client/config/jei/client/jei-client.ini"
    check(
        re.search(
            r"^\s*hideIngredientsWhenNotSearching\s*=\s*true\s*$",
            ini.read_text(encoding="utf-8"),
            re.MULTILINE,
        ),
        "saved JEI setting",
    )
    with drive.session(config_from=original):
        drive.open_chest()
        drive.check_items(0)
        drive.search("diamond pickaxe")
        drive.check_items(1, PICK)


def check_jei(drive):
    sticks = drive("read", "--target", "recipe", "--recipe", STICK)
    planks = sticks["state"]["recipes"][0]["ingredients"][0]["alternatives"]
    check(
        not sticks["truncated"]
        and len(planks) == 13
        and "minecraft:oak_planks" in planks,
        "plank alternatives",
    )
    drive.open_chest()
    drive("infer", "--kind", "sprite", "--sprite", NEXT)
    total = drive.pages(1)
    drive("infer", "--kind", "item", "--item", LOG, "--count", "1")
    check_pages(drive, total)

    check_recipe_ui(drive)


def check_pages(drive, total):
    scan = drive("pages", "--sprite", NEXT, "--timeout-ms", "60000")
    if drive.loader == "fabric":
        check(scan["pages"] == total == 15 and scan["items"] == sum(scan["counts"]) == 2046,
              f"all {total} pages: {scan['items']} item draws")
        return
    check(
        scan["pages"] == total and scan["items"] == 2534,
        f"all {total} pages: {scan['items']} item draws",
    )
    check(
        scan["materials"]["fluid"] == 21 and scan["materials"]["chemical"] == 64,
        "21 fluid and 64 chemical draws",
    )


def check_fence_recipe(drive, total):
    for page in range(1, total + 1):
        result = drive(
            "infer", "--kind", "item", "--background", "jei:output_slot",
            "--item", "minecraft:acacia_fence", "--count", "3", "--all",
        )
        if result["matches"] == 1 and not result["drawTruncated"]:
            print(f"PASS 3 acacia fences on page {page}", flush=True)
            for _ in range(page - 1):
                drive.key("page_up")
            return
        if page < total:
            drive.key("page_down")
            check(drive.pages(page + 1) == total, f"page {page + 1}/{total}")
    raise AssertionError("Missing stick use: 3 acacia fences")


def open_recipes(drive, key):
    screen = drive.key(key)["screenAfter"]
    if screen != "RecipesGui":
        raise RuntimeError(f"JEI key={key} run={drive.run_id}: screenAfter={screen!r}")
    # The key callback sees the new screen before its first completed draw.
    wait = drive("wait", "--frames", "2", "--timeout-ms", "5000")
    if wait["frames"] != 2:
        raise RuntimeError(f"JEI key={key} run={drive.run_id}: incomplete frame wait {wait}")
    snapshot = drive("infer")
    print(f"JEI run={drive.run_id} key={key} frames={wait['frames']} "
          f"screen={snapshot['screen']} drawTruncated={snapshot['drawTruncated']}", flush=True)
    if snapshot["screen"] != "RecipesGui" or snapshot["drawTruncated"]:
        raise RuntimeError("Unexpected or truncated JEI recipe screen")
    return snapshot["elements"]


def check_pickaxe(drive):
    elements = open_recipes(drive, "r")
    items = [e for e in elements if e.get("kind") == "item"]
    cells = [(e.get("cell"), e.get("item"), e.get("count")) for e in items
             if e.get("background") == "jei:slot"]
    outputs = [(e.get("item"), e.get("count")) for e in items
               if e.get("background") == "jei:output_slot"]
    print(f"JEI pickaxe cells={cells} outputs={outputs}", flush=True)
    check(
        cells == [
            (0, "minecraft:diamond", 1),
            (1, "minecraft:diamond", 1),
            (2, "minecraft:diamond", 1),
            (4, STICK, 1),
            (7, STICK, 1),
        ] and outputs == [(PICK, 1)],
        "pickaxe recipe",
    )


def check_recipe_ui(drive):
    drive("resize", "--width", "1600", "--height", "900", "--gui-scale", "3")
    drive.search("diamond pick|ダイヤ ツル")
    check(drive.pages(1) == 1, "page 1/1")
    drive.check_items(1, PICK)
    drive.hover(PICK)
    pick = drive("read", "--target", "recipe", "--item", PICK)
    check(
        not pick["truncated"] and pick["state"]["recipes"][0]["id"] == PICK, "recipe id"
    )
    check_pickaxe(drive)
    drive.key("escape")

    drive.search("@mine stick|@mine 棒", clear=True)
    drive.check_items(1, STICK)
    drive.hover(STICK)
    elements = open_recipes(drive, "u")
    totals = [e["pages"] for e in elements if e.get("kind") == "text" and e.get("page") == 1]
    check(bool(totals), "stick uses page 1")
    total = max(totals)
    check_fence_recipe(drive, total)
    for page in (2, 3):
        drive.key("page_down")
        check(drive.pages(page) == total, f"page {page}/{total}")
    drive.key("escape")

    drive.search("#logs", clear=True)
    drive.check_items(57 if drive.loader == "fabric" else 56)
    drive.hover(LOG)
    drive.key("a")
    drive.check_items(2, LOG)
    drive.click("jei:icons/bookmark_button_enabled")
    drive.check_items(1, LOG)
    drive.click("jei:icons/bookmark_button_disabled")
    drive.check_items(2, LOG)
    drive.click("jei:icons/history_button_disabled")
    drive.check_items(1, PICK)
    drive.click("jei:icons/history_button_enabled")
    drive.check_items(0, PICK)
    drive.open_config()
    drive("text", "--label-key", CONFIG, "--text", "history")
    box = drive("infer", "--label-key", CONFIG)["element"]
    check(
        box["value"] == "history" and "history" in box["narration"],
        "config search and narration",
    )
    drive.key("escape")
    drive("infer", "--label-key", "container.chest")
    drive.key("escape")


def check_mekanism(drive):
    drive("command", "--command", "setblock 0 100 2 air")
    drive.wait_sync("minecraft:air")
    drive("give", "--item", CHAMBER, "--slot", "0")
    drive.wait_sync("hand")
    drive("place", *POSITION, "--block", CHAMBER)
    drive.wait_sync(CHAMBER)
    drive("command", "--command", "item replace entity @p hotbar.0 with minecraft:sand")
    drive(
        "command",
        "--command",
        "item replace entity @p hotbar.1 with minecraft:redstone_block 20",
    )
    drive("interact", "--target", "block", *POSITION)
    drive("infer", "--kind", "sprite", "--sprite", "mekanism:redstone_control/disabled")
    drive.click("mekanism:redstone_control/disabled")
    drive("infer", "--kind", "sprite", "--sprite", "mekanism:redstone_control/high")
    drive.move_stack("minecraft:sand")
    drive.move_stack("minecraft:redstone_block")
    charged = drive.wait_machine(
        lambda s: (s.get("energy_container") or {}).get("stored") == 900
    )
    check(
        charged["control_type"] == "high"
        and charged["progress"] == 0
        and charged["items"][0]["stored"]["type"]["id"] == "minecraft:sand",
        "sand, high, 900",
    )
    drive.click("mekanism:redstone_control/high")
    drive("infer", "--kind", "sprite", "--sprite", "mekanism:redstone_control/low")
    paused = drive.wait_machine(lambda s: s["progress"] == 180)
    check(
        paused["control_type"] == "low" and not paused.get("energy_container"),
        "low, 180, empty",
    )
    drive(
        "command",
        "--command",
        "item replace entity @p hotbar.1 with minecraft:redstone_block 3",
    )
    drive.move_stack("minecraft:redstone_block")
    done = drive.wait_machine(
        lambda s: (
            s["progress"] == 0 and (s.get("energy_container") or {}).get("stored") == 35
        )
    )
    output = drive(
        "infer", "--kind", "slot", "--inventory", "menu", "--item", "minecraft:gravel"
    )["element"]
    slot = done["items"][0]
    check(
        output["item"] == "minecraft:gravel"
        and output["count"] == 1
        and slot["container"] == 1
        and slot["stored"]["type"]["id"] == output["item"]
        and slot["stored"]["amount"] == output["count"],
        "gravel, 35",
    )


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
    jars = list((ROOT / "packages/runner-cli/build/libs").glob("runner-cli-*-all.jar"))
    if len(jars) != 1:
        raise RuntimeError(f"Expected one runner-cli-*-all.jar, found {len(jars)}")
    subprocess.run(
        [sys.executable, Path(__file__).with_name("fetch-mods.py"), "--loader", args.loader],
        cwd=ROOT,
        check=True,
    )
    drive = Drive(args.java, jars[0], args.server, args.check_persistence, args.loader)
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
    except (RuntimeError, OSError, subprocess.CalledProcessError) as exc:
        sys.exit(str(exc))
