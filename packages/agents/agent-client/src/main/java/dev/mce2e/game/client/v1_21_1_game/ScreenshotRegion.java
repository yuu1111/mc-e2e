package dev.mce2e.game.client.v1_21_1_game;

import com.mojang.blaze3d.platform.NativeImage;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.http.BridgeException;
import dev.mce2e.protocol.snapshot.SnapshotDiff.Rect;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

final class ScreenshotRegion {
    private ScreenshotRegion() {}

    static Rect resolve(Rect region, int width, int height) {
        if (region == null) {
            return new Rect(0, 0, width, height);
        }
        if (region.x() + region.width() > width || region.y() + region.height() > height) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "region outside " + width + "x" + height);
        }
        return region;
    }

    static byte[] encode(NativeImage image, Rect region) throws IOException {
        Path temp = Files.createTempFile("mce2e-screenshot-", ".png");
        try {
            write(image, resolve(region, image.getWidth(), image.getHeight()), temp);
            long size = Files.size(temp);
            if (size > Protocol.MAX_SCREENSHOT_BYTES) {
                throw BridgeException.unprocessable(Protocol.SCREENSHOT_TOO_LARGE,
                        "Screenshot PNG exceeds " + Protocol.MAX_SCREENSHOT_BYTES + " bytes",
                        java.util.Map.of("bytes", size, "limit", Protocol.MAX_SCREENSHOT_BYTES));
            }
            return Files.readAllBytes(temp);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    static void write(NativeImage image, Rect region, Path path) throws IOException {
        if (region.width() == image.getWidth() && region.height() == image.getHeight()) {
            image.writeToFile(path);
            return;
        }
        try (NativeImage cropped = new NativeImage(region.width(), region.height(), false)) {
            crop(image, region, cropped);
            cropped.writeToFile(path);
        }
    }

    private static void crop(NativeImage image, Rect region, NativeImage cropped) {
        image.copyRect(cropped, region.x(), region.y(), 0, 0, region.width(), region.height(), false, false);
    }
}
