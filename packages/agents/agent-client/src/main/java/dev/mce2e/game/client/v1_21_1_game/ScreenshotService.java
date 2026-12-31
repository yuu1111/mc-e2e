package dev.mce2e.game.client.v1_21_1_game;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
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
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;

public final class ScreenshotService {
    private final Minecraft minecraft;
    private static volatile Pending pending;

    ScreenshotService(Minecraft minecraft) {
        this.minecraft = minecraft;
    }

    private record Pending(CompletableFuture<BinaryResponse> future, int settleFrames,
                           boolean freezePanorama, ShotOptions options, Map<String, byte[]> layers) {}
    private static int remaining;
    private static RenderTarget uiTarget;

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
                remaining = settleFrames;
                pending = new Pending(future, settleFrames, freezePanorama, options, new LinkedHashMap<>());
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


    public static boolean replaying() {
        return uiTarget != null && RenderSystem.isOnRenderThread();
    }

    public static RenderTarget uiTarget() {
        return uiTarget;
    }

    private static boolean wants(Pending request, String layer) {
        return request != null && !request.future.isDone() && remaining == 0
                && (request.options.stage().equals(layer) || request.options.stage().equals("all"));
    }

    private static RenderTarget createTarget(RenderTarget main) {
        return new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
    }

    private static NativeImage captureTarget(RenderTarget target) {
        return Screenshot.takeScreenshot(target);
    }

    public static void world() {
        Pending request = pending;
        if (!wants(request, "world")) {
            return;
        }
        try {
            captureLayer(request, "world", Minecraft.getInstance().getMainRenderTarget());
        } catch (Exception e) {
            fail(request, e);
        }
    }

    private static void bindColorTexture(RenderTarget target) {
        RenderSystem.bindTexture(colorTexture(target));
    }

    private static int colorTexture(RenderTarget target) {
        return target.getColorTextureId();
    }

    private static void clearTarget(RenderTarget target) {
        target.clear(Minecraft.ON_OSX);
    }

    public static void ui(float partialTick, boolean normal) {
        Pending request = pending;
        if (!wants(request, "ui")) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        RenderTarget target = null;
        try {
            target = createTarget(main);
            target.setClearColor(0, 0, 0, 0);
            clearTarget(target);
            target.bindWrite(true);
            uiTarget = target;
            replay(mc, partialTick, normal);
            captureUi(request, main, target);
        } catch (Exception e) {
            fail(request, e);
        } finally {
            uiTarget = null;
            if (target != null) {
                target.destroyBuffers();
            }
            main.bindWrite(true);
        }
    }

    private static void captureUi(Pending request, RenderTarget main, RenderTarget target) throws IOException {
        try (NativeImage image = new NativeImage(main.width, main.height, false)) {
            bindColorTexture(target);
            image.downloadTexture(0, false);
            image.flipY();
            save(request, "ui", image);
        }
    }

    private static void captureLayer(Pending request, String layer, RenderTarget target) throws IOException {
        try (NativeImage image = captureTarget(target)) {
            save(request, layer, image);
        }
    }

    private static void replay(Minecraft mc, float partialTick, boolean normal) {
        GuiGraphics gui = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
        Window window = WindowResize.window(mc);
        int x = (int) (mc.mouseHandler.xpos() * window.getGuiScaledWidth() / window.getScreenWidth());
        int y = (int) (mc.mouseHandler.ypos() * window.getGuiScaledHeight() / window.getScreenHeight());
        if (normal && mc.level != null) {
            mc.gui.render(gui, partialTick);
        }
        RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        float delta = mc.getDeltaFrameTime();
        if (mc.getOverlay() != null) {
            mc.getOverlay().render(gui, x, y, delta);
        } else if (mc.screen != null) {
            LayerScreen.render(mc.screen, gui, x, y, delta);
        }
        gui.flush();
    }

    private static void fail(Pending request, Exception error) {
        request.future.completeExceptionally(error instanceof BridgeException ? error
                : BridgeException.screenshotFailed(error.toString()));
    }

    private static void save(Pending request, String layer, NativeImage image) throws IOException {
        Rect region = ScreenshotRegion.resolve(request.options.region(), image.getWidth(), image.getHeight());
        request.layers.put(layer, ScreenshotRegion.encode(image, region));
    }

    private static byte[] payload(Pending request) throws IOException {
        if (!request.options.stage().equals("all")) {
            return request.layers.get(request.options.stage());
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.setLevel(Deflater.NO_COMPRESSION);
            for (String layer : ShotOptions.LAYERS) {
                zip.putNextEntry(new ZipEntry(layer + ".png"));
                zip.write(request.layers.get(layer));
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    void frame() {
        Pending current = pending;
        if (current == null) {
            return;
        }
        if (current.future.isDone()) {
            pending = null;
            return;
        }
        if (remaining > 0) {
            remaining--;
            return;
        }
        boolean freezeApplied = freeze();
        pending = null;
        try {
            for (String layer : List.of("world", "ui")) {
                if (wants(current, layer) && !current.layers.containsKey(layer)) {
                    throw BridgeException.unprocessable(Protocol.SCREENSHOT_FAILED, "No " + layer + " render pass in this frame");
                }
            }
            RenderTarget target = minecraft.getMainRenderTarget();
            int width = target.width;
            int height = target.height;
            Rect region = ScreenshotRegion.resolve(current.options.region(), width, height);
            if (wants(current, "final")) {
                captureLayer(current, "final", target);
            }
            byte[] payload = payload(current);
            WindowResize.Size window = WindowResize.size(minecraft);
            int windowWidth = window.framebufferWidth();
            int windowHeight = window.framebufferHeight();
            int guiScale = (int) window.scale();
            int guiScaledWidth = window.scaledWidth();
            int guiScaledHeight = window.scaledHeight();
            String language = minecraft.options.languageCode;
            String screenName = minecraft.screen == null ? null : ClientUiTree.screenName(minecraft.screen);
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
            current.future.complete(new BinaryResponse(payload, current.options.stage().equals("all") ? "application/zip" : "image/png", headers));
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
