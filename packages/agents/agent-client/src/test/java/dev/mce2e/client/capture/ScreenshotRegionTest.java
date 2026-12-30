package dev.mce2e.client.capture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.mojang.blaze3d.platform.NativeImage;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.http.BridgeException;
import dev.mce2e.protocol.snapshot.SnapshotDiff.Rect;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ScreenshotRegionTest {
    @Test
    void uiPngKeepsTransparentBackgroundAndStraightAlphaColors() throws IOException {
        try (var image = new NativeImage(3, 1, true)) {
            image.setPixelABGR(0, 0, UiReadback.straightAlpha(0));
            image.setPixelABGR(1, 0, UiReadback.straightAlpha(0x80402000));
            image.setPixelABGR(2, 0, UiReadback.straightAlpha(0xff000000));
            var png = ImageIO.read(new ByteArrayInputStream(ScreenshotRegion.encode(image, null)));
            assertEquals(0, png.getRGB(0, 0));
            assertEquals(0x80004080, png.getRGB(1, 0));
            assertEquals(0xff000000, png.getRGB(2, 0));
        }
    }

    @Test
    void pngUsesTopLeftCoordinatesAndIncludesTheLastRowAndColumn(@TempDir Path dir) throws IOException {
        var png = dir.resolve("crop.png");
        try (var image = new NativeImage(5, 3, true)) {
            image.setPixel(2, 1, 0xffaabbcc);
            image.setPixel(4, 2, 0xff112233);
            var region = ScreenshotRegion.resolve(new Rect(2, 1, 3, 2), 5, 3);
            ScreenshotRegion.write(image, region, png);
        }
        var cropped = ImageIO.read(png.toFile());
        assertEquals(3, cropped.getWidth());
        assertEquals(2, cropped.getHeight());
        assertEquals(0xffaabbcc, cropped.getRGB(0, 0));
        assertEquals(0xff112233, cropped.getRGB(2, 1));
    }

    @Test
    void regionUsesActualFramebufferBoundsRatherThanClamping() {
        assertEquals(new Rect(0, 0, 5, 3), ScreenshotRegion.resolve(null, 5, 3));
        for (var outside : new Rect[]{new Rect(4, 1, 2, 1), new Rect(0, 2, 1, 2)}) {
            var error = assertThrows(BridgeException.class, () -> ScreenshotRegion.resolve(outside, 5, 3));
            assertEquals(400, error.httpStatus());
            assertEquals(Protocol.INVALID_REQUEST, error.code());
        }
    }
}
