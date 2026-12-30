package dev.mce2e.game.client.v1_21_1_game;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

final class LayerScreen {
    private LayerScreen() {}

    static void render(Screen screen, GuiGraphics gui, int x, int y, float partialTick) {
        ScreenEvents.beforeRender(screen).invoker().beforeRender(screen, gui, x, y, partialTick);
        screen.renderWithTooltip(gui, x, y, partialTick);
        ScreenEvents.afterRender(screen).invoker().afterRender(screen, gui, x, y, partialTick);
    }
}
