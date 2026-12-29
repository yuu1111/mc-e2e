package dev.mce2e.bridge120.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.client.ForgeHooksClient;

final class LayerScreen {
    private LayerScreen() {}

    static void render(Screen screen, GuiGraphics gui, int x, int y, float partialTick) {
        ForgeHooksClient.drawScreen(screen, gui, x, y, partialTick);
    }
}
