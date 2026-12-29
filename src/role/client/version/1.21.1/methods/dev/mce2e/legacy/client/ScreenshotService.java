package dev.mce2e.legacy.client;

import net.minecraft.client.DeltaTracker;

class ScreenshotService {
    public static void ui(DeltaTracker timer, boolean normal) {
        Pending request = pending;
        if (!wants(request, "ui")) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        TextureTarget target = null;
        try {
            target = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
            target.setClearColor(0, 0, 0, 0);
            target.clear(Minecraft.ON_OSX);
            target.bindWrite(true);
            uiTarget = target;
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
            try (NativeImage image = new NativeImage(main.width, main.height, false)) {
                RenderSystem.bindTexture(target.getColorTextureId());
                image.downloadTexture(0, false);
                image.flipY();
                save(request, "ui", image);
            }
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
}
