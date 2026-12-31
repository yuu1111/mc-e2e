package dev.mce2e.v1_14_4.game.client;

import com.mojang.blaze3d.platform.GlStateManager;

class ScreenshotServiceMethods {
    public static boolean replaying() {
        return uiTarget != null && Minecraft.getInstance().isSameThread();
    }

    private static void bindColorTexture(RenderTarget target) {
        GlStateManager.bindTexture(colorTexture(target));
    }

    private static void replay(Minecraft mc, float partialTick, boolean normal) {
        Window window = WindowResize.window(mc);
        int x = (int) (mc.mouseHandler.xpos() * window.getGuiScaledWidth() / window.getScreenWidth());
        int y = (int) (mc.mouseHandler.ypos() * window.getGuiScaledHeight() / window.getScreenHeight());
        if (normal && mc.level != null) {
            mc.gui.render(partialTick);
        }
        GlStateManager.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        float delta = mc.getDeltaFrameTime();
        if (mc.getOverlay() != null) {
            mc.getOverlay().render(x, y, delta);
        } else if (mc.screen != null) {
            LayerScreen.render(mc.screen, x, y, delta);
        }
    }
}
