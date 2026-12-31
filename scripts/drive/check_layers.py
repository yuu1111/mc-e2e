"""Check the test-mod OpenGL or Vulkan screenshot layers (Pillow)."""

import argparse
import os
import uuid
from pathlib import Path

from scripts.drive.session import POSITION, Drive

ROOT = Path(__file__).resolve().parents[2]
MARKERS = {
    "Screen event": ((20, 20, 52, 52), (255, 0, 255)),
    "OpenGL": ((80, 20, 112, 52), (0, 255, 255)),
}


def check_opengl(folder):
    from PIL import Image, ImageChops

    images = {}
    for name in ("world", "ui", "final", "all-world", "all-ui", "all"):
        with Image.open(folder / f"{name}.png") as png:
            if png.size != (1280, 720):
                raise AssertionError(f"{name}: unexpected dimensions: {png.size}")
            images[name] = png.convert("RGBA")
    for name, image in images.items():
        for source, (box, rgb) in MARKERS.items():
            pixels = image.crop(box)
            solid = pixels.getcolors(1) == [(1024, (*rgb, 255))]
            if name.endswith("world"):
                if any(pixel[:3] == rgb for _, pixel in pixels.getcolors(1024)):
                    raise AssertionError(f"{source} leaked into {name}")
            elif not solid:
                raise AssertionError(f"{source} missing from {name}: {pixels.getextrema()}")
        if name.endswith("ui"):
            alpha = image.getchannel("A")
            if alpha.getextrema() != (0, 255) or alpha.getpixel((112, 36)) != 0:
                raise AssertionError(f"{name}: nontransparent background outside GL scissor")
    cached = {key: images[key].getpixel((156, 36)) for key in ("all", "all-ui")}
    phases = {images[key].getpixel((216, 36)) for key in ("all", "all-ui")}
    print(f"cached target: {cached}; stateful callback: {phases}")
    if cached != {"all": (255, 255, 0, 255), "all-ui": (0, 0, 0, 0)}:
        raise AssertionError("Unexpected cached-target behavior")
    if phases != {(255, 0, 0, 255), (0, 255, 0, 255)}:
        raise AssertionError("Expected distinct callback phases on replay")
    delta = ImageChops.difference(images["final"].convert("RGB"), images["all"].convert("RGB"))
    bands = delta.split()
    mask = ImageChops.lighter(ImageChops.lighter(bands[0], bands[1]), bands[2])
    print(f"final vs all (different frames): {1280 * 720 - mask.histogram()[0]} changed pixels, bbox={mask.getbbox()}")
    print(f"PASS: both markers in ui/final, absent from world, alpha and scissor intact: {folder}")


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


def check_vulkan(folder):
    from PIL import Image

    with Image.open(folder / "all.png") as png:
        final = png.convert("RGB")
    for prefix in ("all-", ""):
        with Image.open(folder / f"{prefix}world.png") as world, Image.open(folder / f"{prefix}ui.png") as ui:
            verify(world.convert("RGB"), ui.convert("RGBA"), final)


def open_meter(drive):
    drive("command", "--command", "setblock 0 100 2 mce2e_test:console")
    drive.wait_sync("mce2e_test:console")
    drive("interact", "--target", "block", *POSITION)
    drive("wait", "--client", '{"screen":"ConsoleScreen"}')
    drive("click", "--label", "Meter")
    drive("wait", "--client", '{"screen":"MeterScreen","notificationsClear":true}')
    drive("command", "--command", "tick freeze")


def wait_for_hud(drive):
    drive("wait", "--client",
          '{"inWorld":true,"firstPersonSettled":true,"notificationsClear":true,"footingSectionRendered":true}',
          "--timeout-ms", "45000")


def run(mc, loader, java, jar):
    env = dict(os.environ, MCE2E_MINECRAFT=mc, MCE2E_TEST_LAYER_PROBE="1")
    env.pop("MCE2E_MODS_DIR", None)
    run_id = f"layers-{mc}-{loader}-{uuid.uuid4().hex}".replace(".", "-")
    if mc == "1.21.1":
        env["MCE2E_LANGUAGE"] = "en_us"
        fixture, stages = "gameplay", ("world", "ui", "final", "all")
        prepare, check = open_meter, check_opengl
    else:
        fixture, stages = "new-normal", ("all", "world", "ui")
        prepare, check = wait_for_hud, check_vulkan
    drive = Drive(java, jar, "integrated", loader, env=env, run_id=run_id)
    folder = ROOT / "artifacts/drive" / run_id
    print(loader, folder, flush=True)
    drive("start", "--headless", "--loader", loader, "--test-mod",
          "--fixture", f"packages/scenario/worlds/definitions/{fixture}.json")
    try:
        prepare(drive)
        for layer in stages:
            drive("shot", "--stage", layer, "--out", str(folder / f"{layer}.png"), "--settle-frames", "5")
        check(folder)
    finally:
        drive("stop")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--minecraft", required=True, choices=("1.21.1", "26.4.1"))
    parser.add_argument("--loader", choices=("neoforge", "fabric", "both"), default="both")
    parser.add_argument("--java", default="java")
    parser.add_argument("--jar", type=Path)
    args = parser.parse_args()
    if args.jar is None:
        args.jar, = (ROOT / "build/packages/runner-cli/libs").glob("runner-cli-*-all.jar")
    for loader in (("neoforge", "fabric") if args.loader == "both" else (args.loader,)):
        run(args.minecraft, loader, args.java, args.jar.resolve())


if __name__ == "__main__":
    main()
