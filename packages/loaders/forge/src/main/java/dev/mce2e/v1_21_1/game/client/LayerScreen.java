package dev.mce2e.v1_21_1.game.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.neoforge.client.ClientHooks;

final class LayerScreen {
    private LayerScreen() {}

    static void render(Screen screen, GuiGraphics gui, int x, int y, float partialTick) {
        ClientHooks.drawScreen(screen, gui, x, y, partialTick);
    }
}
