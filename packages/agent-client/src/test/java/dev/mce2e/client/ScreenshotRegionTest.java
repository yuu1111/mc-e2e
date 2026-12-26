package dev.mce2e.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.mojang.blaze3d.platform.NativeImage;
import dev.mce2e.protocol.BridgeException;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.snapshot.SnapshotDiff.Rect;
import java.io.IOException;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ScreenshotRegionTest {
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
