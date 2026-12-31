package dev.mce2e.v1_21_1.fixture.console;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.opengl.GL11;

public final class LayerProbe {
    public static final boolean ENABLED = "1".equals(System.getenv("MCE2E_TEST_LAYER_PROBE"));

    private static com.mojang.blaze3d.pipeline.RenderTarget cached;
    private static boolean eventPhase;

    private LayerProbe() {}

    public static void event(GuiGraphics gui) {
        gui.fill(10, 10, 26, 26, 0xffff00ff);
        eventPhase = !eventPhase;
        gui.fill(100, 10, 116, 26, eventPhase ? 0xffff0000 : 0xff00ff00);
        gui.flush();
    }

    static void direct(GuiGraphics gui) {
        gui.flush();
        drawTargets();
    }

    private static void drawTargets() {
        com.mojang.blaze3d.pipeline.RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
        target.bindWrite(true);
        boolean clipped = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        int[] box = new int[4];
        float[] clear = new float[4];
        GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, box);
        GL11.glGetFloatv(GL11.GL_COLOR_CLEAR_VALUE, clear);
        try {
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL11.glScissor(80, target.height - 52, 32, 32);
            GL11.glClearColor(0, 1, 1, 1);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
            if (cached == null) { cached = target; }
            cached.bindWrite(true);
            GL11.glScissor(140, target.height - 52, 32, 32);
            GL11.glClearColor(1, 1, 0, 1);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
            target.bindWrite(true);
        } finally {
            GL11.glClearColor(clear[0], clear[1], clear[2], clear[3]);
            GL11.glScissor(box[0], box[1], box[2], box[3]);
            if (!clipped) { GL11.glDisable(GL11.GL_SCISSOR_TEST); }
        }
    }
}
