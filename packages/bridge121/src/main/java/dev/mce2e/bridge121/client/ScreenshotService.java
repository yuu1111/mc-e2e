package dev.mce2e.bridge121.client;

import dev.mce2e.protocol.BinaryResponse;
import dev.mce2e.protocol.BridgeException;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.ShotOptions;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;

public final class ScreenshotService {
    private final Minecraft minecraft;
    private static volatile Pending pending;

    ScreenshotService(Minecraft minecraft) {
        this.minecraft = minecraft;
    }

    private record Pending(CompletableFuture<BinaryResponse> future, int settleFrames,
                           boolean freezePanorama, ShotOptions options) {}
    private int remaining;

    public static boolean freeze() {
        return pending != null && pending.freezePanorama && Minecraft.getInstance().screen instanceof TitleScreen;
    }

    public BinaryResponse capture(int settleFrames, boolean freezePanorama, ShotOptions options) {
        CompletableFuture<BinaryResponse> future = new CompletableFuture<>();
        try {
            minecraft.execute(() -> {
                Pending existing = pending;
                if (existing != null && !existing.future.isDone()) {
                    future.completeExceptionally(BridgeException.conflict(
                            Protocol.SCREENSHOT_IN_PROGRESS, "Another screenshot is already pending"));
                    return;
                }
                if (!options.stage().equals("final")) {
                    future.completeExceptionally(BridgeException.badRequest(Protocol.INVALID_REQUEST, "Only final stage is available"));
                    return;
                }
                remaining = settleFrames;
                pending = new Pending(future, settleFrames, freezePanorama, options);
            });
        } catch (RuntimeException e) {
            throw BridgeException.unavailable(Protocol.GAME_THREAD_UNAVAILABLE, "Game thread rejected the screenshot task");
        }
        try {
            return future.get(Protocol.SCREENSHOT_TIMEOUT_MS, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            future.cancel(false);
            throw BridgeException.timeout("Screenshot was not captured within " + Protocol.SCREENSHOT_TIMEOUT_MS + " ms");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw BridgeException.internal("Interrupted while waiting for the screenshot");
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof BridgeException bridgeException) {
                throw bridgeException;
            }
            if (cause instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw BridgeException.screenshotFailed("Screenshot capture failed");
        }
    }


    void frame() {
        Pending current = pending;
        if (current == null) return;
        if (current.future.isDone()) {
            pending = null;
            return;
        }
        if (remaining-- > 0) return;
        boolean freezeApplied = freeze();
        pending = null;
        try (var image = Screenshot.takeScreenshot(minecraft.getMainRenderTarget())) {
            int width = image.getWidth();
            int height = image.getHeight();
            var region = ScreenshotRegion.resolve(current.options.region(), width, height);
            byte[] payload = ScreenshotRegion.encode(image, region);
            var window = minecraft.getWindow();
            int windowWidth = window.getWidth();
            int windowHeight = window.getHeight();
            int guiScale = (int) window.getGuiScale();
            int guiScaledWidth = window.getGuiScaledWidth();
            int guiScaledHeight = window.getGuiScaledHeight();
            String language = minecraft.options.languageCode;
            String screenName = minecraft.screen == null ? null : minecraft.screen.getClass().getSimpleName();
            Map<String, String> headers = new LinkedHashMap<>();
            headers.put("X-Mce2e-Protocol-Version", Protocol.VERSION);
            headers.put("X-Mce2e-Stage", current.options.stage());
            headers.put("X-Mce2e-Width", Integer.toString(region.width()));
            headers.put("X-Mce2e-Height", Integer.toString(region.height()));
            headers.put("X-Mce2e-Source-Width", Integer.toString(width));
            headers.put("X-Mce2e-Source-Height", Integer.toString(height));
            headers.put("X-Mce2e-Region-X", Integer.toString(region.x()));
            headers.put("X-Mce2e-Region-Y", Integer.toString(region.y()));
            headers.put("X-Mce2e-Window-Width", Integer.toString(windowWidth));
            headers.put("X-Mce2e-Window-Height", Integer.toString(windowHeight));
            headers.put("X-Mce2e-Gui-Scale", Integer.toString(guiScale));
            headers.put("X-Mce2e-Gui-Scaled-Width", Integer.toString(guiScaledWidth));
            headers.put("X-Mce2e-Gui-Scaled-Height", Integer.toString(guiScaledHeight));
            headers.put("X-Mce2e-Language", language == null ? "unknown" : language);
            headers.put("X-Mce2e-Screen", screenName == null ? "none" : screenName);
            headers.put("X-Mce2e-Sha256", sha256Hex(payload));
            headers.put("X-Mce2e-Captured-At", Instant.now().toString());
            headers.put("X-Mce2e-Settle-Frames", Integer.toString(current.settleFrames));
            headers.put("X-Mce2e-Freeze-Panorama", Boolean.toString(freezeApplied));
            current.future.complete(new BinaryResponse(payload, "image/png", headers));
        } catch (BridgeException e) {
            current.future.completeExceptionally(e);
        } catch (Exception e) {
            current.future.completeExceptionally(BridgeException.screenshotFailed(e.toString()));
        }
    }

    private static String sha256Hex(byte[] bytes) throws NoSuchAlgorithmException {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        return HexFormat.of().formatHex(digest.digest(bytes));
    }
}
