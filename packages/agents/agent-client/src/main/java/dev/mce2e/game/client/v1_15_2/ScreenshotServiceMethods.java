package dev.mce2e.game.client.v1_15_2;

class ScreenshotServiceMethods {
    private static int colorTexture(RenderTarget target) {
        return target.colorTextureId;
    }

    private static void replay(Minecraft mc, float partialTick, boolean normal) {
        Window window = mc.getWindow();
        int x = (int) (mc.mouseHandler.xpos() * window.getGuiScaledWidth() / window.getScreenWidth());
        int y = (int) (mc.mouseHandler.ypos() * window.getGuiScaledHeight() / window.getScreenHeight());
        if (normal && mc.level != null) {
            mc.gui.render(partialTick);
        }
        RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        float delta = mc.getDeltaFrameTime();
        if (mc.getOverlay() != null) {
            mc.getOverlay().render(x, y, delta);
        } else if (mc.screen != null) {
            LayerScreen.render(mc.screen, x, y, delta);
        }
    }
}
