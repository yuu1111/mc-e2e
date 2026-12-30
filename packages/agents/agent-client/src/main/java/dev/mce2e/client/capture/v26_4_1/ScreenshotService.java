package dev.mce2e.client.capture.v26_4_1;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.mce2e.client.display.HeadlessMode;
import dev.mce2e.client.ui.ClientUiTree;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.http.BinaryResponse;
import dev.mce2e.protocol.http.BridgeException;
import dev.mce2e.protocol.snapshot.ShotOptions;
import dev.mce2e.protocol.snapshot.SnapshotDiff.Rect;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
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
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import org.lwjgl.sdl.SDLMouse;

public final class ScreenshotService {
    private final Minecraft minecraft;
    private static volatile Pending pending;

    public ScreenshotService(Minecraft minecraft) {
        this.minecraft = minecraft;
    }

    public BinaryResponse capture(int settleFrames, boolean freezePanorama) {
        return capture(settleFrames, freezePanorama, new ShotOptions(ShotOptions.DEFAULT_STAGE, null));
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
                if (minecraft.gui.screen() != null) {
                    long handle = minecraft.getWindow().handle();
                    if (HeadlessMode.active()) {
                        minecraft.mouseHandler.setIgnoreFirstMove();
                        minecraft.mouseHandler.onMove(handle, 1, 1, 0, 0);
                    } else {
                        SDLMouse.SDL_WarpMouseInWindow(handle, 1.0f, 1.0f);
                    }
                }
                if (freezePanorama && minecraft.gui.screen() instanceof TitleScreen) {
                    minecraft.gameRenderer.panorama().holdSpin();
                }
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

    public void afterLevel() {
        Pending current = pending;
        if (current != null && !current.worldRequested && current.ready("world")) {
            current.worldRequested = true;
            if (!current.all()) {
                pending = null;
            }
            readback(current, "world", minecraft.gameRenderer.mainRenderTarget());
        }
    }

    public static void beginUi() {
        Pending current = pending;
        if (current == null || current.ui != null || !current.ready("ui")) {
            return;
        }
        try {
            RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
            current.ui = new TextureTarget("mc-e2e UI", main.width, main.height, main.getColorTexture().getFormat(), null);
            RenderSystem.getDevice().createCommandEncoder().clearColorTexture(current.ui.getColorTexture(), GuiRenderer.CLEAR_COLOR);
        } catch (RuntimeException failure) {
            uiFailed(failure);
        }
    }

    public static RenderTarget uiTarget() {
        Pending current = pending;
        return current == null || current.future.isDone() ? null : current.ui;
    }

    public static void uiFailed(RuntimeException failure) {
        pending.future.completeExceptionally(BridgeException.screenshotFailed(
                "UI capture failed: " + failure.getClass().getSimpleName()));
    }

    public void onRenderFramePost() {
        Pending current = pending;
        if (current == null) {
            return;
        }
        if (!current.future.isDone() && current.framesRemaining > 0) {
            current.framesRemaining--;
            return;
        }
        pending = null;
        try {
            if (current.future.isDone()) {
                return;
            }
            if ((current.ready("world") && !current.worldRequested) || (current.ready("ui") && current.ui == null)) {
                current.future.completeExceptionally(BridgeException.unprocessable(Protocol.SCREENSHOT_FAILED,
                        "No " + (current.ready("world") && !current.worldRequested ? "world" : "ui") + " render pass in this frame"));
                return;
            }
            if (current.ready("ui")) {
                readback(current, "ui", current.ui);
            }
            if (current.ready("final")) {
                readback(current, "final", minecraft.gameRenderer.mainRenderTarget());
            }
        } finally {
            if (current.ui != null) {
                RenderSystem.queueFencedTask(current.ui::destroyBuffers);
            }
        }
    }

    private void readback(Pending current, String stage, RenderTarget target) {
        Screen screen = minecraft.gui.screen();
        String screenName = screen == null ? null : ClientUiTree.typeName(screen.getClass());
        String language = minecraft.options.languageCode;
        int windowWidth = minecraft.getWindow().getWidth();
        int windowHeight = minecraft.getWindow().getHeight();
        int guiScale = minecraft.getWindow().getGuiScale();
        int guiScaledWidth = minecraft.getWindow().getGuiScaledWidth();
        int guiScaledHeight = minecraft.getWindow().getGuiScaledHeight();
        boolean freezeApplied = current.freezePanorama && screen instanceof TitleScreen;
        int width = target.width;
        int height = target.height;
        try {
            Rect region = ScreenshotRegion.resolve(current.options.region(), width, height);
            CompletableFuture<byte[]> png = new CompletableFuture<>();
            png.whenComplete((bytes, error) -> {
                if (error != null) {
                    current.future.completeExceptionally(error);
                    return;
                }
                if (current.future.isDone()) {
                    return;
                }
                try {
                    byte[] payload = current.accept(stage, bytes);
                    if (payload == null) {
                        return;
                    }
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
                    current.future.complete(new BinaryResponse(payload, current.all() ? "application/zip" : "image/png", headers));
                } catch (Exception failure) {
                    current.future.completeExceptionally(failure);
                }
            });
            if (stage.equals("ui")) {
                UiReadback.capture(target, region, png);
            } else {
                Screenshot.takeScreenshot(target, image -> {
                    try (image) {
                        png.complete(ScreenshotRegion.encode(image, region));
                    } catch (Throwable failure) {
                        png.completeExceptionally(failure);
                    }
                });
            }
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
        private final ShotOptions options;
        private RenderTarget ui;

        private final Map<String, byte[]> layers = new LinkedHashMap<>();
        private boolean worldRequested;

        private boolean all() {
            return options.stage().equals("all");
        }

        private synchronized byte[] accept(String stage, byte[] png) throws IOException {
            if (!all()) {
                return png;
            }
            layers.put(stage, png);
            if (layers.size() < ShotOptions.LAYERS.size()) {
                return null;
            }
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            try (ZipOutputStream zip = new ZipOutputStream(output)) {
                zip.setLevel(Deflater.NO_COMPRESSION);
                for (String layer : ShotOptions.LAYERS) {
                    zip.putNextEntry(new ZipEntry(layer + ".png"));
                    zip.write(layers.get(layer));
                    zip.closeEntry();
                }
            }
            return output.toByteArray();
        }


        private Pending(CompletableFuture<BinaryResponse> future, int settleFrames, boolean freezePanorama, ShotOptions options) {
            this.future = future;
            this.settleFrames = settleFrames;
            this.framesRemaining = settleFrames;
            this.freezePanorama = freezePanorama;
            this.options = options;
        }

        private boolean ready(String stage) {
            return !future.isDone() && framesRemaining == 0 && (all() || options.stage().equals(stage));
        }
    }
}
