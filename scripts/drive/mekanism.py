import time

from .session import POSITION, check

CHAMBER = "mekanism:enrichment_chamber"


def wait_machine(drive, condition):
    deadline = time.monotonic() + 30
    while True:
        nbt = drive("inspect", *POSITION)
        state = nbt["state"]
        if nbt["truncated"] or nbt["source"] != "nbt" or state.get("id") != CHAMBER:
            raise RuntimeError("Missing machine NBT")
        if condition(state):
            return state
        if time.monotonic() >= deadline:
            raise TimeoutError(
                f"Machine timeout: progress={state.get('progress')}, control={state.get('control_type')}"
            )


def check_mekanism(drive):
    drive("command", "--command", "setblock 0 100 2 air")
    drive.wait_sync("minecraft:air")
    drive("give", "--item", CHAMBER, "--slot", "0")
    drive.wait_sync(CHAMBER, hand=True)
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
    charged = wait_machine(
        drive,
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
    paused = wait_machine(drive, lambda s: s["progress"] == 180)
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
    done = wait_machine(
        drive,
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
