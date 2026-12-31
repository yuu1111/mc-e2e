package dev.mce2e.v1_20_1.fixture;

class MachineScreenMethods {
    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void renderBackground(GuiGraphics g);

    @Override
    public boolean mouseScrolled(double x, double y, double vertical);
}
