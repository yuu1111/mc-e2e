package dev.mce2e.game.client.v1_21_1_game;

import dev.mce2e.client.observation.Observation;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.Window;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.execution.MainThreadExecutor;
import dev.mce2e.protocol.http.BridgeException;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

final class WindowResize {
    static JsonObject execute(JsonObject request, MainThreadExecutor mainThread) {
        if (request.size() != 3 || !request.has("width") || !request.has("height") || !request.has("guiScale")) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Expected width, height and guiScale");
        }
        int width = Observation.positiveInt(request, "width", 0, 999999);
        int height = Observation.positiveInt(request, "height", 0, 999999);
        int scale = Observation.positiveInt(request, "guiScale", 0, 999999);
        mainThread.call(() -> {
            Minecraft mc = Minecraft.getInstance();
            Window window = WindowResize.window(mc);
            if (window.isFullscreen()) {
                throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Windowed mode required");
            }
            GLFW.glfwSetWindowSize(window.getWindow(), width, height);
            setGuiScale(mc, scale);
            applyResize(mc);
            return null;
        });
        JsonObject wait = new JsonObject();
        wait.addProperty("frames", 3);
        wait.addProperty("timeoutMs", 4000);
        if (!Observation.sample(wait, false).get("success").getAsBoolean()) {
            throw BridgeException.timeout("Resize frames");
        }
        return mainThread.call(() -> {
            Minecraft mc = Minecraft.getInstance();
            Window window = WindowResize.window(mc);
            RenderTarget target = mc.getMainRenderTarget();
            boolean matches = window.getScreenWidth() == width && window.getScreenHeight() == height
                    && window.getGuiScale() == scale && target.width == window.getWidth() && target.height == window.getHeight();
            JsonObject result = Observation.result(matches, matches ? "ok" : "resize_mismatch");
            result.addProperty("width", window.getScreenWidth());
            result.addProperty("height", window.getScreenHeight());
            result.addProperty("framebufferWidth", target.width);
            result.addProperty("framebufferHeight", target.height);
            result.addProperty("guiScale", window.getGuiScale());
            result.addProperty("guiScaledWidth", window.getGuiScaledWidth());
            result.addProperty("guiScaledHeight", window.getGuiScaledHeight());
            result.addProperty("language", language(mc));
            return result;
        });
    }

    private static void applyResize(Minecraft mc) {
        mc.resizeDisplay();
    }

    static Window window(Minecraft mc) {
        return mc.getWindow();
    }

    private static void setGuiScale(Minecraft mc, int scale) {
        mc.options.guiScale().set(scale);
    }

    private static String language(Minecraft mc) {
        return mc.getLanguageManager().getSelected();
    }
}
