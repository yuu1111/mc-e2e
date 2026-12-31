package dev.mce2e.v1_13_2.game.client;

class ScreenshotServiceMethods {
    private static RenderTarget createTarget(RenderTarget main) {
        return new RenderTarget(main.width, main.height, true);
    }

    private static void clearTarget(RenderTarget target) {
        target.framebufferClear();
    }

    private static void replay(Minecraft mc, float partialTick, boolean normal) {
        if (normal && mc.level != null) {
            mc.gui.render(partialTick);
        }
        GlStateManager.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT);
        if (mc.screen != null) {
            Window window = WindowResize.window(mc);
            int x = (int) (mc.mouseHandler.xpos() * window.getGuiScaledWidth() / window.getScreenWidth());
            int y = (int) (mc.mouseHandler.ypos() * window.getGuiScaledHeight() / window.getScreenHeight());
            LayerScreen.render(mc.screen, x, y, mc.getDeltaFrameTime());
        }
    }
}
