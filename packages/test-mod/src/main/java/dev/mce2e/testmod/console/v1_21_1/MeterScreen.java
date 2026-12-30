package dev.mce2e.testmod.console.v1_21_1;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public final class MeterScreen extends Screen {
    private int charge = 25;

    MeterScreen() {
        super(Component.literal("Meter"));
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.literal("Charge"), ignored -> charge = Math.min(100, charge + 25))
                .bounds(width / 2 - 50, height / 2 + 8, 100, 20).build());
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (LayerProbe.ENABLED) { LayerProbe.direct(graphics); }
        int x = width / 2 - 50;
        int y = height / 2 - 12;
        graphics.fill(x - 20, y - 10, x + 120, y + 50, 0xff142131);
        graphics.blitSprite(ResourceLocation.withDefaultNamespace("hud/heart/full"), x - 14, y, 9, 9);
        graphics.fill(x - 1, y - 1, x + 101, y + 9, 0xff354250);
        graphics.fill(x, y, x + charge, y + 8, 0xff50ef98);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
