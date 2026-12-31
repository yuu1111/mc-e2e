package dev.mce2e.v26_4_1.client.display;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.Window.FramebufferSize;
import com.mojang.blaze3d.platform.Window;
import dev.mce2e.client.mixin.WindowAccess;
import dev.mce2e.client.observation.Observation;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.execution.MainThreadExecutor;
import dev.mce2e.protocol.http.BridgeException;
import java.nio.IntBuffer;
import java.util.Set;
import net.minecraft.client.Minecraft;
import org.lwjgl.sdl.SDLError;
import org.lwjgl.sdl.SDLVideo;
import org.lwjgl.system.MemoryStack;

public final class DisplayResize {
    private DisplayResize() {}

    public static JsonObject execute(JsonObject request, MainThreadExecutor mainThread) {
        if (!request.keySet().equals(Set.of("width", "height", "guiScale"))) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Expected width, height and guiScale");
        }
        int width = Observation.positiveInt(request, "width", 0, 999_999);
        int height = Observation.positiveInt(request, "height", 0, 999_999);
        int scale = Observation.positiveInt(request, "guiScale", 0, 999_999);
        mainThread.call(() -> {
            Window window = Minecraft.getInstance().getWindow();
            if (((WindowAccess) (Object) window).mce2e$isWindowFullscreen()) {
                throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Resize requires a windowed client");
            }
            if (!SDLVideo.SDL_SetWindowSize(window.handle(), width, height)
                    || !SDLVideo.SDL_SyncWindow(window.handle())) {
                throw BridgeException.internal("SDL resize failed: " + SDLError.SDL_GetError());
            }
            return null;
        });
        awaitFrames();
        mainThread.call(() -> {
            Minecraft client = Minecraft.getInstance();
            Window window = client.getWindow();
            try (MemoryStack stack = MemoryStack.stackPush()) {
                IntBuffer w = stack.mallocInt(1);
                IntBuffer h = stack.mallocInt(1);
                if (!SDLVideo.SDL_GetWindowSize(window.handle(), w, h)) {
                    throw BridgeException.internal("SDL size query failed: " + SDLError.SDL_GetError());
                }
                if (window.getScreenWidth() != w.get(0) || window.getScreenHeight() != h.get(0)) {
                    ((WindowAccess) (Object) window).mce2e$onResize(w.get(0), h.get(0));
                }
            }
            FramebufferSize pixels = window.queryFramebufferSize();
            if (window.getWidth() != pixels.width() || window.getHeight() != pixels.height()) {
                ((WindowAccess) (Object) window).mce2e$onFramebufferResize(pixels.width(), pixels.height());
            }
            client.options.guiScale().set(scale);
            return null;
        });
        awaitFrames();
        return mainThread.call(() -> {
            Minecraft client = Minecraft.getInstance();
            Window window = client.getWindow();
            RenderTarget target = client.gameRenderer.mainRenderTarget();
            FramebufferSize pixels = window.queryFramebufferSize();
            boolean matches = window.getScreenWidth() == width && window.getScreenHeight() == height
                    && window.getGuiScale() == scale && target.width == pixels.width() && target.height == pixels.height()
                    && window.getWidth() == target.width && window.getHeight() == target.height;
            JsonObject result = Observation.result(matches, matches ? "ok" : "resize_mismatch");
            result.addProperty("width", window.getScreenWidth());
            result.addProperty("height", window.getScreenHeight());
            result.addProperty("framebufferWidth", target.width);
            result.addProperty("framebufferHeight", target.height);
            result.addProperty("guiScale", window.getGuiScale());
            result.addProperty("guiScaledWidth", window.getGuiScaledWidth());
            result.addProperty("guiScaledHeight", window.getGuiScaledHeight());
            result.addProperty("language", client.getLanguageManager().getSelected());
            return result;
        });
    }

    private static void awaitFrames() {
        JsonObject request = new JsonObject();
        request.addProperty("frames", 2);
        request.addProperty("timeoutMs", 4000);
        if (!Observation.sample(request, false).get("success").getAsBoolean()) {
            throw BridgeException.timeout("Waiting for resize frames");
        }
    }
}
