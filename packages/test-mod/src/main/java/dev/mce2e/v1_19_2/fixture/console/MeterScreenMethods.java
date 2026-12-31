package dev.mce2e.v1_19_2.fixture.console;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.GameRenderer;

class MeterScreenMethods {
    @Override
    protected void init() {
        addRenderableWidget(new Button(width / 2 - 50, height / 2 + 8, 100, 20, Component.nullToEmpty("Charge"),
                ignored -> charge = Math.min(100, charge + 25)));
    }

    @Override
    public void render(PoseStack graphics, int mouseX, int mouseY, float partialTick);

    @Override
    public void renderBackground(PoseStack graphics) {
        if (LayerProbe.ENABLED) { LayerProbe.direct(graphics); }
        int x = width / 2 - 50;
        int y = height / 2 - 12;
        fill(graphics, x - 20, y - 10, x + 120, y + 50, 0xff142131);
        drawHeart(graphics, x - 14, y);
        fill(graphics, x - 1, y - 1, x + 101, y + 9, 0xff354250);
        fill(graphics, x, y, x + charge, y + 8, 0xff50ef98);
    }

    private void drawHeart(PoseStack graphics, int x, int y) {
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, GUI_ICONS_LOCATION);
        blit(graphics, x, y, 52, 0, 9, 9);
    }
}
