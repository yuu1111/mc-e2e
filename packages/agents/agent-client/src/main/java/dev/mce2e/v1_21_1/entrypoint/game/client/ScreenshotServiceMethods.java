package dev.mce2e.v1_21_1.entrypoint.game.client;

import net.minecraft.client.DeltaTracker;

class ScreenshotServiceMethods {
    public static void ui(DeltaTracker partialTick, boolean normal);

    private static void replay(Minecraft mc, DeltaTracker timer, boolean normal) {
        GuiGraphics gui = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
        Window window = mc.getWindow();
        int x = (int) (mc.mouseHandler.xpos() * window.getGuiScaledWidth() / window.getScreenWidth());
        int y = (int) (mc.mouseHandler.ypos() * window.getGuiScaledHeight() / window.getScreenHeight());
        if (normal && mc.level != null) {
            mc.gui.render(gui, timer);
        }
        RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        float delta = timer.getGameTimeDeltaTicks();
        if (mc.getOverlay() != null) {
            mc.getOverlay().render(gui, x, y, delta);
        } else if (mc.screen != null) {
            LayerScreen.render(mc.screen, gui, x, y, delta);
        }
        gui.flush();
    }
}
