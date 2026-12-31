package dev.mce2e.game.client.v1_12_2;

import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;

class ScreenshotRegionMethods {
    static byte[] encode(BufferedImage image, Rect region) throws IOException;

    static void write(BufferedImage image, Rect region, Path path) throws IOException {
        if (!ImageIO.write(crop(image, region), "png", path.toFile())) {
            throw new IOException("Missing PNG encoder");
        }
    }

    private static BufferedImage crop(BufferedImage image, Rect region) {
        return image.getSubimage(region.x(), region.y(), region.width(), region.height());
    }
}
