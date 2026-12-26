package dev.mce2e.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.mce2e.protocol.BridgeException;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.snapshot.SnapshotDiff.Rect;
import java.io.IOException;
import java.nio.file.Path;

final class ScreenshotRegion {
    private ScreenshotRegion() {}

    static Rect resolve(Rect region, int width, int height) {
        if (region == null) return new Rect(0, 0, width, height);
        if (region.x() + region.width() > width || region.y() + region.height() > height) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "region outside " + width + "x" + height);
        }
        return region;
    }

    static void write(NativeImage image, Rect region, Path path) throws IOException {
        if (region.width() == image.getWidth() && region.height() == image.getHeight()) {
            image.writeToFile(path);
            return;
        }
        try (var cropped = new NativeImage(region.width(), region.height(), false)) {
            image.copyRect(cropped, region.x(), region.y(), 0, 0, region.width(), region.height(), false, false);
            cropped.writeToFile(path);
        }
    }
}
