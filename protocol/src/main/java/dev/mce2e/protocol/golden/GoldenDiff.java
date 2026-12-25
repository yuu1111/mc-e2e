package dev.mce2e.protocol.golden;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import javax.imageio.ImageIO;

public final class GoldenDiff {
    public static final int DEFAULT_CHANNEL_THRESHOLD = 8;
    public static final double DEFAULT_MAX_DIFF_PIXEL_RATIO = 0.001;

    private GoldenDiff() {}

    public record Options(int channelThreshold, double maxDiffPixelRatio) {
        public Options {
            if (channelThreshold < 0 || channelThreshold > 255) {
                throw new IllegalArgumentException("channelThreshold must be between 0 and 255");
            }
            if (!(maxDiffPixelRatio >= 0.0 && maxDiffPixelRatio <= 1.0)) {
                throw new IllegalArgumentException("maxDiffPixelRatio must be between 0.0 and 1.0");
            }
        }

        public static Options defaults() {
            return new Options(DEFAULT_CHANNEL_THRESHOLD, DEFAULT_MAX_DIFF_PIXEL_RATIO);
        }
    }

    public record Result(
            boolean match,
            boolean sameDimensions,
            int goldenWidth,
            int goldenHeight,
            int actualWidth,
            int actualHeight,
            long totalPixels,
            long diffPixels,
            double diffPixelRatio,
            int maxChannelDelta,
            int channelThreshold,
            double maxDiffPixelRatio
    ) {}

    public static Result compare(Path goldenPath, Path actualPath, Options options) throws IOException {
        BufferedImage golden = readImage(goldenPath);
        BufferedImage actual = readImage(actualPath);
        return compare(golden, actual, options);
    }

    public static Result compare(BufferedImage golden, BufferedImage actual, Options options) {
        if (golden == null || actual == null || options == null) {
            throw new NullPointerException("golden, actual, and options are required");
        }
        int goldenWidth = golden.getWidth();
        int goldenHeight = golden.getHeight();
        int actualWidth = actual.getWidth();
        int actualHeight = actual.getHeight();
        if (goldenWidth != actualWidth || goldenHeight != actualHeight) {
            long totalPixels = (long) goldenWidth * goldenHeight;
            return new Result(false, false, goldenWidth, goldenHeight, actualWidth, actualHeight,
                    totalPixels, totalPixels, totalPixels == 0 ? 0.0 : 1.0, 255,
                    options.channelThreshold(), options.maxDiffPixelRatio());
        }
        long totalPixels = (long) goldenWidth * goldenHeight;
        long diffPixels = 0;
        int maxChannelDelta = 0;
        for (int y = 0; y < goldenHeight; y++) {
            for (int x = 0; x < goldenWidth; x++) {
                int goldenPixel = golden.getRGB(x, y);
                int actualPixel = actual.getRGB(x, y);
                int delta = maxChannelDelta(goldenPixel, actualPixel);
                if (delta > maxChannelDelta) {
                    maxChannelDelta = delta;
                }
                if (delta > options.channelThreshold()) {
                    diffPixels++;
                }
            }
        }
        double diffPixelRatio = totalPixels == 0 ? 0.0 : (double) diffPixels / totalPixels;
        boolean match = diffPixelRatio <= options.maxDiffPixelRatio();
        return new Result(match, true, goldenWidth, goldenHeight, actualWidth, actualHeight,
                totalPixels, diffPixels, diffPixelRatio, maxChannelDelta,
                options.channelThreshold(), options.maxDiffPixelRatio());
    }

    public static void writeDiffImage(Path goldenPath, Path actualPath, Options options, Path outputPath) throws IOException {
        BufferedImage golden = readImage(goldenPath);
        BufferedImage actual = readImage(actualPath);
        writeDiffImage(golden, actual, options, outputPath);
    }

    public static void writeDiffImage(BufferedImage golden, BufferedImage actual, Options options, Path outputPath) throws IOException {
        if (golden.getWidth() != actual.getWidth() || golden.getHeight() != actual.getHeight()) {
            throw new IllegalArgumentException("Cannot create a diff image for different dimensions");
        }
        BufferedImage diff = new BufferedImage(golden.getWidth(), golden.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < golden.getHeight(); y++) {
            for (int x = 0; x < golden.getWidth(); x++) {
                int actualPixel = actual.getRGB(x, y);
                int delta = maxChannelDelta(golden.getRGB(x, y), actualPixel);
                if (delta > options.channelThreshold()) {
                    diff.setRGB(x, y, 0xFFFF0000);
                } else {
                    int gray = (((actualPixel >> 16) & 0xFF) + ((actualPixel >> 8) & 0xFF) + (actualPixel & 0xFF)) / 3;
                    diff.setRGB(x, y, 0xFF000000 | (gray << 16) | (gray << 8) | gray);
                }
            }
        }
        if (!ImageIO.write(diff, "png", outputPath.toFile())) {
            throw new IOException("No PNG writer available");
        }
    }

    private static BufferedImage readImage(Path path) throws IOException {
        BufferedImage image = ImageIO.read(path.toFile());
        if (image == null) {
            throw new IOException("Unsupported or unreadable image: " + path);
        }
        return image;
    }

    private static int maxChannelDelta(int first, int second) {
        return Math.max(
                Math.max(Math.abs(((first >> 24) & 0xFF) - ((second >> 24) & 0xFF)),
                        Math.abs(((first >> 16) & 0xFF) - ((second >> 16) & 0xFF))),
                Math.max(Math.abs(((first >> 8) & 0xFF) - ((second >> 8) & 0xFF)),
                        Math.abs((first & 0xFF) - (second & 0xFF)))
        );
    }
}
