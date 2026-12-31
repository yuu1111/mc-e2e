package dev.mce2e.v1_19_2.fixture.console;

import com.mojang.blaze3d.vertex.PoseStack;

class ConsoleScreenMethods {
    @Override
    protected void init() {
        Button button = new Button(width / 2 - 60, height / 2, 120, 20, power.label(), power::toggle);
        SemanticUi.describe(button, power::info);
        addRenderableWidget(button);
        addRenderableWidget(new Button(width / 2 - 60, height / 2 + 23, 120, 20, Component.nullToEmpty("Meter"),
                ignored -> Minecraft.getInstance().setScreen(new MeterScreen())));
    }

    @Override
    public void render(PoseStack graphics, int mouseX, int mouseY, float partialTick);

    @Override
    public void renderBackground(PoseStack graphics) {
        int x = width / 2;
        int y = height / 2;
        fill(graphics, 0, 0, width, height, 0xff101821);
        fill(graphics, x - 80, y - 40, x + 80, y + 40, 0xff243245);
        fill(graphics, x - 80, y - 40, x + 80, y - 37, power.enabled ? 0xff50ef98 : 0xffec8064);
        drawCenteredString(graphics, font, title, x, y - 21, 0xffffffff);
    }
}
