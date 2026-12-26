package dev.mce2e.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import dev.mce2e.protocol.snapshot.SnapshotDiff.Rect;
import java.util.concurrent.CompletableFuture;

final class UiReadback {
    private UiReadback() {}

    // Minecraft の標準スクリーンショットは透明な画素まで不透明に変えてしまう。
    static void capture(RenderTarget target, Rect region, CompletableFuture<byte[]> result) {
        var device = RenderSystem.getDevice();
        var texture = target.getColorTexture();
        if (texture.getFormat().blockSize() != Integer.BYTES) {
            throw new IllegalStateException("Expected a four-byte UI color texture");
        }
        int width = target.width;
        int height = target.height;
        var buffer = device.createBuffer(() -> "mc-e2e UI pixels", GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST,
                (long) width * height * Integer.BYTES);
        try {
            device.createCommandEncoder().copyTextureToBuffer(texture, buffer, 0L, 0);
            RenderSystem.queueFencedTask(() -> {
                try (buffer; var view = buffer.map(true, false);
                     var image = new NativeImage(region.width(), region.height(), false)) {
                    var pixels = view.data();
                    for (int y = 0; y < region.height(); y++) {
                        int row = (height - 1 - region.y() - y) * width + region.x();
                        for (int x = 0; x < region.width(); x++) {
                            int pixel = pixels.getInt((row + x) * Integer.BYTES);
                            image.setPixelABGR(x, y, straightAlpha(pixel));
                        }
                    }
                    result.complete(ScreenshotRegion.encode(image, null));
                } catch (Throwable error) {
                    result.completeExceptionally(error);
                }
            });
        } catch (RuntimeException | Error error) {
            buffer.close();
            throw error;
        }
    }

    static int straightAlpha(int pixel) {
        int alpha = pixel >>> 24;
        if (alpha == 255) return pixel;
        if (alpha == 0) return 0;
        int result = alpha << 24;
        for (int shift = 0; shift < 24; shift += 8) {
            int channel = (pixel >>> shift) & 255;
            result |= Math.min(255, (channel * 255 + alpha / 2) / alpha) << shift;
        }
        return result;
    }
}
