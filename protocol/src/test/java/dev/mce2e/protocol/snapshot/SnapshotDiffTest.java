package dev.mce2e.protocol.snapshot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SnapshotDiffTest {
    private static final SnapshotDiff.Options DEFAULTS = SnapshotDiff.Options.defaults();

    @TempDir
    Path tempDir;

    @Test
    void identicalImagesMatch() {
        BufferedImage image = gradient(16, 12);
        SnapshotDiff.Result result = SnapshotDiff.compare(image, gradient(16, 12), DEFAULTS);
        assertTrue(result.match());
        assertTrue(result.sameDimensions());
        assertEquals(192, result.totalPixels());
        assertEquals(0, result.diffPixels());
        assertEquals(0.0, result.diffPixelRatio());
        assertEquals(0, result.maxChannelDelta());
    }

    @Test
    void differenceAboveChannelThresholdIsCounted() {
        BufferedImage snapshot = solid(10, 10, 0xFF000000);
        BufferedImage actual = solid(10, 10, 0xFF000000);
        actual.setRGB(3, 4, 0xFF0A0000);
        SnapshotDiff.Result result = SnapshotDiff.compare(snapshot, actual, new SnapshotDiff.Options(8, 0.01));
        assertEquals(1, result.diffPixels());
        assertEquals(0.01, result.diffPixelRatio());
        assertEquals(10, result.maxChannelDelta());
        assertTrue(result.match());

        SnapshotDiff.Result strict = SnapshotDiff.compare(snapshot, actual, new SnapshotDiff.Options(8, 0.0099));
        assertFalse(strict.match());
    }

    @Test
    void differenceAtChannelThresholdIsIgnored() {
        BufferedImage snapshot = solid(4, 4, 0xFF000000);
        BufferedImage actual = solid(4, 4, 0xFF000000);
        actual.setRGB(1, 1, 0xFF080000);
        SnapshotDiff.Result result = SnapshotDiff.compare(snapshot, actual, DEFAULTS);
        assertTrue(result.match());
        assertEquals(0, result.diffPixels());
        assertEquals(8, result.maxChannelDelta());
    }

    @Test
    void customThresholdControlsCount() {
        BufferedImage snapshot = solid(2, 2, 0xFF000000);
        BufferedImage actual = solid(2, 2, 0xFF000000);
        actual.setRGB(0, 0, 0xFF000003);
        SnapshotDiff.Result result = SnapshotDiff.compare(snapshot, actual, new SnapshotDiff.Options(2, 0.0));
        assertFalse(result.match());
        assertEquals(1, result.diffPixels());
        assertEquals(3, result.maxChannelDelta());
    }

    @Test
    void dimensionMismatchIsMismatch() {
        SnapshotDiff.Result result = SnapshotDiff.compare(solid(4, 4, 0xFF000000), solid(5, 4, 0xFF000000), DEFAULTS);
        assertFalse(result.match());
        assertFalse(result.sameDimensions());
        assertEquals(16, result.totalPixels());
        assertEquals(16, result.diffPixels());
        assertEquals(1.0, result.diffPixelRatio());
    }

    @Test
    void invalidOptionsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new SnapshotDiff.Options(-1, 0.0));
        assertThrows(IllegalArgumentException.class, () -> new SnapshotDiff.Options(256, 0.0));
        assertThrows(IllegalArgumentException.class, () -> new SnapshotDiff.Options(8, -0.1));
        assertThrows(IllegalArgumentException.class, () -> new SnapshotDiff.Options(8, 1.1));
        assertThrows(IllegalArgumentException.class, () -> new SnapshotDiff.Options(8, Double.NaN));
    }

    @Test
    void pngFilesCanBeComparedAndDiffImageWritten() throws Exception {
        Path snapshot = tempDir.resolve("snapshot.png");
        Path actual = tempDir.resolve("actual.png");
        Path diff = tempDir.resolve("diff.png");
        ImageIO.write(solid(8, 8, 0xFF112233), "png", snapshot.toFile());
        BufferedImage changed = solid(8, 8, 0xFF112233);
        changed.setRGB(2, 2, 0xFFFF0000);
        ImageIO.write(changed, "png", actual.toFile());

        SnapshotDiff.Result result = SnapshotDiff.compare(snapshot, actual, new SnapshotDiff.Options(8, 0.0));
        assertFalse(result.match());
        assertEquals(1, result.diffPixels());

        SnapshotDiff.writeDiffImage(snapshot, actual, new SnapshotDiff.Options(8, 0.0), diff);
        assertTrue(Files.exists(diff));
        BufferedImage diffImage = ImageIO.read(diff.toFile());
        assertEquals(0xFFFF0000, diffImage.getRGB(2, 2));
    }

    private static BufferedImage solid(int width, int height, int argb) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                image.setRGB(x, y, argb);
            }
        }
        return image;
    }

    private static BufferedImage gradient(int width, int height) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                image.setRGB(x, y, 0xFF000000 | (x * 7 << 16) | (y * 11 << 8) | ((x + y) * 3 & 0xFF));
            }
        }
        return image;
    }
}
