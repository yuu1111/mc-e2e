package dev.mce2e.protocol.snapshot;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import javax.imageio.ImageIO;

public final class SnapshotDiff {
    public static final int DEFAULT_CHANNEL_THRESHOLD = 8;
    public static final double DEFAULT_MAX_DIFF_PIXEL_RATIO = 0.001;

    private SnapshotDiff() {}

    public record Rect(int x, int y, int width, int height) {
        public Rect {
            if (x < 0 || y < 0 || width <= 0 || height <= 0
                    || x > Integer.MAX_VALUE - width || y > Integer.MAX_VALUE - height) {
                throw new IllegalArgumentException("Expected non-negative x/y, positive width/height and edges within int range");
            }
        }

        private void requireInside(int imageWidth, int imageHeight, String field) {
            if (x + width > imageWidth || y + height > imageHeight) {
                throw new IllegalArgumentException(field + " outside " + imageWidth + "x" + imageHeight + ": " + this);
            }
        }
    }

    public record Options(int channelThreshold, double maxDiffPixelRatio, Rect region, List<Rect> masks) {
        public Options(int channelThreshold, double maxDiffPixelRatio) {
            this(channelThreshold, maxDiffPixelRatio, null, List.of());
        }

        public Options {
            if (channelThreshold < 0 || channelThreshold > 255) {
                throw new IllegalArgumentException("channelThreshold must be between 0 and 255");
            }
            if (!(maxDiffPixelRatio >= 0.0 && maxDiffPixelRatio <= 1.0)) {
                throw new IllegalArgumentException("maxDiffPixelRatio must be between 0.0 and 1.0");
            }
            masks = List.copyOf(masks);
        }

        public void validateDimensions(int width, int height) {
            Rect area = area(width, height);
            area.requireInside(width, height, "region");
            for (Rect mask : masks) {
                mask.requireInside(width, height, "mask");
            }
            for (int y = area.y(); y < area.y() + area.height(); y++) {
                if (nextUnmasked(area.x(), y) < area.x() + area.width()) {
                    return;
                }
            }
            throw new IllegalArgumentException("masks exclude all pixels in the comparison region");
        }

        private Rect area(int width, int height) {
            return region == null ? new Rect(0, 0, width, height) : region;
        }

        private int nextUnmasked(int x, int y) {
            for (int i = 0; i < masks.size(); i++) {
                Rect mask = masks.get(i);
                if (y >= mask.y() && y < mask.y() + mask.height()
                        && x >= mask.x() && x < mask.x() + mask.width()) {
                    x = mask.x() + mask.width();
                    i = -1;
                }
            }
            return x;
        }

        public static Options defaults() {
            return new Options(DEFAULT_CHANNEL_THRESHOLD, DEFAULT_MAX_DIFF_PIXEL_RATIO);
        }
    }

    public record Result(
            boolean match,
            boolean sameDimensions,
            int snapshotWidth,
            int snapshotHeight,
            int actualWidth,
            int actualHeight,
            long totalPixels,
            long diffPixels,
            double diffPixelRatio,
            int maxChannelDelta,
            int channelThreshold,
            double maxDiffPixelRatio
    ) {}

    public static Result compare(Path snapshotPath, Path actualPath, Options options) throws IOException {
        BufferedImage snapshot = readImage(snapshotPath);
        BufferedImage actual = readImage(actualPath);
        return compare(snapshot, actual, options);
    }

    public static Result compare(BufferedImage snapshot, BufferedImage actual, Options options) {
        return compare(snapshot, actual, options, null);
    }

    private static Result compare(BufferedImage snapshot, BufferedImage actual, Options options, BufferedImage diff) {
        if (snapshot == null || actual == null || options == null) {
            throw new NullPointerException("snapshot, actual, and options are required");
        }
        int snapshotWidth = snapshot.getWidth();
        int snapshotHeight = snapshot.getHeight();
        int actualWidth = actual.getWidth();
        int actualHeight = actual.getHeight();
        if (snapshotWidth != actualWidth || snapshotHeight != actualHeight) {
            long totalPixels = (long) snapshotWidth * snapshotHeight;
            return new Result(false, false, snapshotWidth, snapshotHeight, actualWidth, actualHeight,
                    totalPixels, totalPixels, totalPixels == 0 ? 0.0 : 1.0, 255,
                    options.channelThreshold(), options.maxDiffPixelRatio());
        }
        options.validateDimensions(snapshotWidth, snapshotHeight);
        Rect area = options.area(snapshotWidth, snapshotHeight);
        long totalPixels = 0;
        long diffPixels = 0;
        int maxChannelDelta = 0;
        for (int y = area.y(); y < area.y() + area.height(); y++) {
            for (int x = options.nextUnmasked(area.x(), y); x < area.x() + area.width(); x = options.nextUnmasked(x + 1, y)) {
                totalPixels++;
                int snapshotPixel = snapshot.getRGB(x, y);
                int actualPixel = actual.getRGB(x, y);
                int delta = maxChannelDelta(snapshotPixel, actualPixel);
                if (delta > maxChannelDelta) {
                    maxChannelDelta = delta;
                }
                boolean changed = delta > options.channelThreshold();
                if (changed) {
                    diffPixels++;
                }
                if (diff != null) {
                    diff.setRGB(x, y, changed ? 0xFFFF0000 : grayscale(actualPixel));
                }
            }
        }
        double diffPixelRatio = (double) diffPixels / totalPixels;
        boolean match = diffPixelRatio <= options.maxDiffPixelRatio();
        return new Result(match, true, snapshotWidth, snapshotHeight, actualWidth, actualHeight,
                totalPixels, diffPixels, diffPixelRatio, maxChannelDelta,
                options.channelThreshold(), options.maxDiffPixelRatio());
    }

    public static void writeDiffImage(Path snapshotPath, Path actualPath, Options options, Path outputPath) throws IOException {
        BufferedImage snapshot = readImage(snapshotPath);
        BufferedImage actual = readImage(actualPath);
        writeDiffImage(snapshot, actual, options, outputPath);
    }

    public static void writeDiffImage(BufferedImage snapshot, BufferedImage actual, Options options, Path outputPath) throws IOException {
        if (snapshot.getWidth() != actual.getWidth() || snapshot.getHeight() != actual.getHeight()) {
            throw new IllegalArgumentException("Cannot create a diff image for different dimensions");
        }
        BufferedImage diff = new BufferedImage(snapshot.getWidth(), snapshot.getHeight(), BufferedImage.TYPE_INT_ARGB);
        compare(snapshot, actual, options, diff);
        if (!ImageIO.write(diff, "png", outputPath.toFile())) {
            throw new IOException("No PNG writer available");
        }
    }

    private static int grayscale(int pixel) {
        int gray = (((pixel >> 16) & 0xFF) + ((pixel >> 8) & 0xFF) + (pixel & 0xFF)) / 3;
        return 0xFF000000 | (gray << 16) | (gray << 8) | gray;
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
