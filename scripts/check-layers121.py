"""Check 1.21.1 screen-event and raw OpenGL pixels in real client captures (Pillow)."""

import argparse
import os
import runpy
from pathlib import Path

from PIL import Image, ImageChops

ROOT = Path(__file__).resolve().parents[1]
API = runpy.run_path(str(ROOT / "scripts/drive-jei-mekanism.py"))
MARKERS = {
    "Screen event": ((20, 20, 52, 52), (255, 0, 255)),
    "OpenGL": ((80, 20, 112, 52), (0, 255, 255)),
}


def check_images(folder):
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


def run(loader, java, jar):
    drive = API["Drive"](java, jar, "integrated", False, loader)
    drive.env = dict(os.environ, MCE2E_MINECRAFT="1.21.1", MCE2E_TEST_LAYER_PROBE="1", MCE2E_LANGUAGE="en_us")
    drive.env.pop("MCE2E_MODS_DIR", None)
    folder = ROOT / "artifacts/drive" / drive.run_id
    print(loader, folder, flush=True)
    drive("start", "--headless", "--loader", loader, "--test-mod",
          "--fixture", "packages/scenario/fixtures/gameplay.json")
    try:
        drive("command", "--command", "setblock 0 100 2 mce2e_test:console")
        drive.wait_sync("mce2e_test:console")
        drive("interact", "--target", "block", *API["POSITION"])
        drive("wait", "--client", '{"screen":"ConsoleScreen"}')
        drive("click", "--label", "Meter")
        drive("wait", "--client", '{"screen":"MeterScreen","notificationsClear":true}')
        drive("command", "--command", "tick freeze")
        for layer in ("world", "ui", "final", "all"):
            drive("shot", "--stage", layer, "--out", str(folder / f"{layer}.png"), "--settle-frames", "5")
        check_images(folder)
    finally:
        drive("stop")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--loader", choices=("neoforge", "fabric", "both"), default="both")
    parser.add_argument("--java", default="java")
    parser.add_argument("--jar", type=Path)
    args = parser.parse_args()
    if args.jar is None:
        args.jar, = (ROOT / "packages/runner-cli/build/libs").glob("runner-cli-*-all.jar")
    for loader in (("neoforge", "fabric") if args.loader == "both" else (args.loader,)):
        run(loader, args.java, args.jar.resolve())


if __name__ == "__main__":
    main()
