package dev.mce2e.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import dev.mce2e.protocol.BinaryResponse;
import dev.mce2e.protocol.BridgeException;
import dev.mce2e.protocol.Protocol;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import org.lwjgl.sdl.SDLMouse;

final class ScreenshotService {
    private final Minecraft minecraft;
    private volatile Pending pending;

    ScreenshotService(Minecraft minecraft) {
        this.minecraft = minecraft;
    }

    BinaryResponse capture(int settleFrames, boolean freezePanorama) {
        CompletableFuture<BinaryResponse> future = new CompletableFuture<>();
        try {
            minecraft.execute(() -> {
                Pending existing = pending;
                if (existing != null && !existing.future.isDone()) {
                    future.completeExceptionally(BridgeException.conflict(
                            Protocol.SCREENSHOT_IN_PROGRESS, "Another screenshot is already pending"));
                    return;
                }
                if (minecraft.gui.screen() != null) {
                    long handle = minecraft.getWindow().handle();
                    if (HeadlessMode.active()) {
                        // A native warp could move the desktop pointer even though the window is hidden.
                        minecraft.mouseHandler.setIgnoreFirstMove();
                        minecraft.mouseHandler.onMove(handle, 1, 1, 0, 0);
                    } else {
                        SDLMouse.SDL_WarpMouseInWindow(handle, 1.0f, 1.0f);
                    }
                }
                if (freezePanorama && minecraft.gui.screen() instanceof TitleScreen) {
                    minecraft.gameRenderer.panorama().holdSpin();
                }
                pending = new Pending(future, settleFrames, settleFrames, freezePanorama);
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

    void onRenderFramePost(RenderFrameEvent.Post event) {
        Pending current = pending;
        if (current == null) {
            return;
        }
        if (current.future.isDone()) {
            pending = null;
            return;
        }
        if (current.framesRemaining > 0) {
            current.framesRemaining--;
            return;
        }
        pending = null;
        Screen screen = minecraft.gui.screen();
        String screenName = screen == null ? null : ClientUiTree.typeName(screen.getClass());
        String language = minecraft.options.languageCode;
        int windowWidth = minecraft.getWindow().getWidth();
        int windowHeight = minecraft.getWindow().getHeight();
        int guiScale = minecraft.getWindow().getGuiScale();
        int guiScaledWidth = minecraft.getWindow().getGuiScaledWidth();
        int guiScaledHeight = minecraft.getWindow().getGuiScaledHeight();
        boolean freezeApplied = current.freezePanorama && screen instanceof TitleScreen;
        RenderTarget target = minecraft.gameRenderer.mainRenderTarget();
        int width = target.width;
        int height = target.height;
        try {
            Screenshot.takeScreenshot(target, image -> {
                try {
                    Path temp = Files.createTempFile("mce2e-screenshot-", ".png");
                    try {
                        image.writeToFile(temp);
                        byte[] bytes = Files.readAllBytes(temp);
                        if (bytes.length > Protocol.MAX_SCREENSHOT_BYTES) {
                            throw BridgeException.unprocessable(Protocol.SCREENSHOT_TOO_LARGE,
                                    "Screenshot PNG exceeds " + Protocol.MAX_SCREENSHOT_BYTES + " bytes",
                                    Map.of("bytes", bytes.length, "limit", Protocol.MAX_SCREENSHOT_BYTES));
                        }
                        Map<String, String> headers = new LinkedHashMap<>();
                        headers.put("X-Mce2e-Protocol-Version", Protocol.VERSION);
                        headers.put("X-Mce2e-Width", Integer.toString(width));
                        headers.put("X-Mce2e-Height", Integer.toString(height));
                        headers.put("X-Mce2e-Window-Width", Integer.toString(windowWidth));
                        headers.put("X-Mce2e-Window-Height", Integer.toString(windowHeight));
                        headers.put("X-Mce2e-Gui-Scale", Integer.toString(guiScale));
                        headers.put("X-Mce2e-Gui-Scaled-Width", Integer.toString(guiScaledWidth));
                        headers.put("X-Mce2e-Gui-Scaled-Height", Integer.toString(guiScaledHeight));
                        headers.put("X-Mce2e-Language", language == null ? "unknown" : language);
                        headers.put("X-Mce2e-Screen", screenName == null ? "none" : screenName);
                        headers.put("X-Mce2e-Sha256", sha256Hex(bytes));
                        headers.put("X-Mce2e-Captured-At", Instant.now().toString());
                        headers.put("X-Mce2e-Settle-Frames", Integer.toString(current.settleFrames));
                        headers.put("X-Mce2e-Freeze-Panorama", Boolean.toString(freezeApplied));
                        current.future.complete(new BinaryResponse(bytes, "image/png", headers));
                    } finally {
                        Files.deleteIfExists(temp);
                    }
                } catch (Throwable t) {
                    current.future.completeExceptionally(t);
                } finally {
                    image.close();
                }
            });
        } catch (Throwable t) {
            current.future.completeExceptionally(t);
        }
    }

    private static String sha256Hex(byte[] bytes) throws NoSuchAlgorithmException {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        return HexFormat.of().formatHex(digest.digest(bytes));
    }

    private static final class Pending {
        private final CompletableFuture<BinaryResponse> future;
        private final int settleFrames;
        private int framesRemaining;
        private final boolean freezePanorama;

        private Pending(CompletableFuture<BinaryResponse> future, int settleFrames, int framesRemaining, boolean freezePanorama) {
            this.future = future;
            this.settleFrames = settleFrames;
            this.framesRemaining = framesRemaining;
            this.freezePanorama = freezePanorama;
        }
    }
}
