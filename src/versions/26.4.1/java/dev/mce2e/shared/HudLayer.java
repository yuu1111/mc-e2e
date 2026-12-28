package dev.mce2e.shared;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

public final class HudLayer implements ClientHud {
    @Override
    public Screen screen(Minecraft game) {
        return game.gui.screen();
    }

    @Override
    public void clearToasts(Minecraft game) {
        game.gui.toastManager().clear();
    }

    @Override
    public void setVignette(Minecraft game, float brightness) {
        game.gui.hud.vignetteBrightness = brightness;
    }
}
