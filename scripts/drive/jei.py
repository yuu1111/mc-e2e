import re

from .session import ROOT, Drive, check

CONFIG = "mezz_config_gui.config.screen.search"
NEXT = "jei:icons/arrow_next_v2"
PICK = "minecraft:diamond_pickaxe"
STICK = "minecraft:stick"
LOG = "minecraft:oak_log"


class JeiDrive(Drive):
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

    def open_config(self):
        for _ in range(2):
            self.click("jei:icons/config_button")
            self("wait", "--frames", "3")
        self("infer", "--label-key", CONFIG)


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
