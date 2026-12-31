package dev.mce2e.v1_19_2.game.client;

import com.mojang.blaze3d.vertex.PoseStack;

class ScreenshotServiceMethods {
    private static void replay(Minecraft mc, float partialTick, boolean normal) {
        PoseStack gui = new PoseStack();
        Window window = mc.getWindow();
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
    }
}
