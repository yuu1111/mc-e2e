package dev.mce2e.game.client.v1_19_2;

class ScreenshotRegionMethods {
    private static void crop(NativeImage image, Rect region, NativeImage cropped) {
        for (int y = 0; y < region.height(); y++) {
            for (int x = 0; x < region.width(); x++) {
                cropped.setPixelRGBA(x, y, image.getPixelRGBA(region.x() + x, region.y() + y));
            }
        }
    }
}
