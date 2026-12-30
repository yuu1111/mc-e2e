package dev.mce2e.protocol.snapshot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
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
    void masksIgnoreOnlyCoveredDifferencesAndLeaveDefaultComparisonUnchanged() {
        BufferedImage snapshot = solid(4, 2, 0xFF000000);
        BufferedImage actual = solid(4, 2, 0xFF000000);
        actual.setRGB(1, 0, 0xFFFFFFFF);
        var masked = new SnapshotDiff.Options(8, 0.0, null, List.of(new SnapshotDiff.Rect(1, 0, 2, 1)));
        SnapshotDiff.Result result = SnapshotDiff.compare(snapshot, actual, masked);
        assertTrue(result.match());
        assertEquals(6, result.totalPixels());
        assertEquals(0, result.maxChannelDelta());

        SnapshotDiff.Result unmasked = SnapshotDiff.compare(snapshot, actual, DEFAULTS);
        assertFalse(unmasked.match());
        assertEquals(0.125, unmasked.diffPixelRatio());
    }

    @Test
    void regionAndOverlappingMasksSelectTheSamePixelsForRatioAndDiffImage() throws Exception {
        BufferedImage snapshot = solid(6, 4, 0xFF000000);
        BufferedImage actual = solid(6, 4, 0xFF000000);
        actual.setRGB(0, 1, 0xFFFFFFFF);
        actual.setRGB(1, 1, 0xFFFFFFFF);
        actual.setRGB(3, 1, 0xFFFFFFFF);
        actual.setRGB(4, 1, 0xFF100000);
        var options = new SnapshotDiff.Options(8, 0.19, new SnapshotDiff.Rect(1, 1, 4, 2),
                List.of(new SnapshotDiff.Rect(0, 1, 3, 1), new SnapshotDiff.Rect(2, 1, 2, 1)));

        SnapshotDiff.Result result = SnapshotDiff.compare(snapshot, actual, options);
        assertFalse(result.match());
        assertEquals(5, result.totalPixels());
        assertEquals(1, result.diffPixels());
        assertEquals(0.2, result.diffPixelRatio());
        assertEquals(16, result.maxChannelDelta());

        Path output = tempDir.resolve("diff.png");
        SnapshotDiff.writeDiffImage(snapshot, actual, options, output);
        BufferedImage diff = ImageIO.read(output.toFile());
        assertEquals(0, diff.getRGB(0, 1));
        assertEquals(0, diff.getRGB(3, 1));
        assertEquals(0xFFFF0000, diff.getRGB(4, 1));
        assertEquals(0xFF000000, diff.getRGB(4, 2));
    }

    @Test
    void invalidRectanglesAndEmptyComparisonsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new SnapshotDiff.Rect(-1, 0, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> new SnapshotDiff.Rect(0, 0, 1, 0));
        assertThrows(IllegalArgumentException.class, () -> new SnapshotDiff.Rect(Integer.MAX_VALUE, 0, 1, 1));
        BufferedImage image = solid(2, 1, 0xFF000000);
        var outside = new SnapshotDiff.Rect(1, 0, 2, 1);
        var covered = List.of(new SnapshotDiff.Rect(1, 0, 1, 1), new SnapshotDiff.Rect(0, 0, 1, 1));
        for (var options : List.of(new SnapshotDiff.Options(8, 0, outside, List.of()),
                new SnapshotDiff.Options(8, 0, null, List.of(outside)),
                new SnapshotDiff.Options(8, 0, null, covered))) {
            assertThrows(IllegalArgumentException.class, () -> SnapshotDiff.compare(image, image, options));
        }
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
