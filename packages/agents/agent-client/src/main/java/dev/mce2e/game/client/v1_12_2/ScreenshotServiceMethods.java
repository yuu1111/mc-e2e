package dev.mce2e.game.client.v1_12_2;

import java.awt.image.BufferedImage;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.client.gui.ScaledResolution;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.BufferUtils;
import java.nio.IntBuffer;
import net.minecraft.client.renderer.texture.TextureUtil;

class ScreenshotServiceMethods {
    private static BufferedImage captureTarget(RenderTarget target) {
        return ScreenShotHelper.createScreenshot(target.framebufferWidth, target.framebufferHeight, target);
    }

    private static void captureLayer(Pending request, String layer, RenderTarget target) throws IOException {
        save(request, layer, captureTarget(target));
    }

    private static void save(Pending request, String layer, BufferedImage image) throws IOException;

    private static void captureUi(Pending request, RenderTarget main, RenderTarget target) throws IOException {
        int width = target.framebufferTextureWidth;
        int height = target.framebufferTextureHeight;
        IntBuffer pixels = BufferUtils.createIntBuffer(width * height);
        bindColorTexture(target);
        GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, pixels);
        int[] argb = new int[pixels.remaining()];
        pixels.get(argb);
        TextureUtil.processPixelValues(argb, width, height);
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, width, height, argb, 0, width);
        save(request, "ui", image);
    }

    private static void replay(Minecraft mc, float partialTick, boolean normal) {
        if (normal && mc.world != null) {
            mc.ingameGUI.renderGameOverlay(partialTick);
        }
        GlStateManager.clear(GL11.GL_DEPTH_BUFFER_BIT);
        if (mc.currentScreen != null) {
            ScaledResolution gui = WindowResize.window(mc);
            int x = LwjglInput.mouseX() * gui.getScaledWidth() / mc.displayWidth;
            int y = gui.getScaledHeight() - LwjglInput.mouseY() * gui.getScaledHeight() / mc.displayHeight - 1;
            LayerScreen.render(mc.currentScreen, x, y, partialTick);
        }
    }
}
