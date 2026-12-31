package dev.mce2e.game.client.v1_12_2;

import dev.mce2e.game.client.mixin.MinecraftAccess;
import net.minecraft.client.gui.ScaledResolution;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.DisplayMode;
import org.lwjgl.LWJGLException;

class WindowResizeMethods {
    static Size size(Minecraft mc) {
        ScaledResolution gui = window(mc);
        return new Size(Display.getWidth(), Display.getHeight(), mc.displayWidth, mc.displayHeight,
                gui.getScaleFactor(), gui.getScaledWidth(), gui.getScaledHeight());
    }

    static ScaledResolution window(Minecraft mc) {
        return new ScaledResolution(mc);
    }

    private static void resize(Minecraft mc, int width, int height, int scale) {
        if (mc.isFullScreen()) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Windowed mode required");
        }
        try {
            if (Display.getParent() != null) {
                Display.getParent().setSize(width, height);
            } else {
                Display.setDisplayMode(new DisplayMode(width, height));
            }
        } catch (LWJGLException failure) {
            throw new IllegalStateException("LWJGL display resize failed", failure);
        }
        setGuiScale(mc, scale);
        applyResize(mc);
    }

    private static void applyResize(Minecraft mc) {
        ((MinecraftAccess) mc).mce2e$resize(Display.getWidth(), Display.getHeight());
    }

    private static String language(Minecraft mc) {
        return mc.gameSettings.language;
    }
}
