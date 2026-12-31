package dev.mce2e.v1_20_1.fixture.console;

class MeterScreenMethods {
    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void renderBackground(GuiGraphics graphics);

    private void drawHeart(GuiGraphics graphics, int x, int y) {
        graphics.blit(new ResourceLocation("textures/gui/icons.png"), x, y, 52, 0, 9, 9);
    }
}
