"""Check the 26.4.1 Vulkan screenshot layers against an optional test-mod HUD."""

import argparse
import os
import runpy
import uuid
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
Drive = runpy.run_path(str(ROOT / "scripts/drive-jei-mekanism.py"))["Drive"]


def check_pixel(image, point, expected, stage, tolerance=2):
    actual = image.getpixel(point)
    if any(abs(a - b) > tolerance for a, b in zip(actual, expected, strict=True)):
        raise RuntimeError(f"{stage} at {point}: expected {expected}, received {actual}")


def verify(world, ui, final):
    if not world.size == ui.size == final.size:
        raise RuntimeError(f"layer sizes: {world.size}, {ui.size}, {final.size}")
    x, y = ui.width // 4, ui.height // 4
    opaque, translucent = (x - 6, y), (x + 6, y)
    check_pixel(ui, opaque, (255, 0, 255, 255), "UI opaque")
    check_pixel(ui, translucent, (0, 255, 255, 128), "UI straight alpha")
    check_pixel(final, opaque, (255, 0, 255), "final opaque")
    for point in (opaque, translucent):
        background = world.getpixel(point)
        if max(background) - min(background) > 16 or background == final.getpixel(point):
            raise RuntimeError(f"expected stone without HUD at {point}: {background}")
    if not all(b > a for a, b in zip(world.getpixel(translucent)[1:], final.getpixel(translucent)[1:])):
        raise RuntimeError("translucent HUD not blended over the world")
    width = 0
    while x - width > 0 and ui.getpixel((x - width - 1, y))[3] == 255:
        width += 1
    scale = width // 16
    if not scale or width != 16 * scale:
        raise RuntimeError(f"unexpected opaque HUD width: {width}")
    for dx, dy in [(-20, 0), (20, 0), (-4, -12), (4, 12)]:
        point = (x + dx * scale, y + dy * scale)
        check_pixel(ui, point, (0, 0, 0, 0), "UI outside scissor")
    print(f"PASS {ui.size} world, clipped HUD, straight alpha and final blend", flush=True)


def run(java, jar, loader):
    drive = Drive(java, jar, "integrated", False, loader)
    drive.env = dict(os.environ, MCE2E_MINECRAFT="26.4.1", MCE2E_TEST_LAYER_PROBE="1")
    drive.env.pop("MCE2E_MODS_DIR", None)
    drive.run_id = f"layers26-{loader}-{uuid.uuid4().hex}"
    out = ROOT / "artifacts/drive" / drive.run_id
    print(loader, out, flush=True)
    drive("start", "--headless", "--test-mod", "--loader", loader,
          "--fixture", "packages/scenario/fixtures/new-normal.json")
    try:
        drive("wait", "--client",
              '{"inWorld":true,"firstPersonSettled":true,"notificationsClear":true,"footingSectionRendered":true}',
              "--timeout-ms", "45000")
        for stage in ("all", "world", "ui"):
            drive("shot", "--stage", stage, "--out", str(out / (stage + ".png")), "--settle-frames", "5")
        final = Image.open(out / "all.png").convert("RGB")
        for prefix in ("all-", ""):
            world = Image.open(out / (prefix + "world.png")).convert("RGB")
            ui = Image.open(out / (prefix + "ui.png")).convert("RGBA")
            verify(world, ui, final)
    finally:
        drive("stop")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--java", default="java")
    parser.add_argument("--loader", choices=("both", "neoforge", "fabric"), default="both")
    args = parser.parse_args()
    runner, = (ROOT / "packages/runner-cli/build/libs").glob("runner-cli-*-all.jar")
    for selected in (("neoforge", "fabric") if args.loader == "both" else (args.loader,)):
        run(args.java, runner, selected)
