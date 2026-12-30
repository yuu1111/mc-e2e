package dev.mce2e.shared.v1_21_1;

import dev.mce2e.shared.ClientHud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

public final class ClientHudImpl implements ClientHud {
    @Override
    public Screen screen(Minecraft game) {
        return game.screen;
    }

    @Override
    public void clearToasts(Minecraft game) {
        game.getToasts().clear();
    }

    @Override
    public void setVignette(Minecraft game, float brightness) {
        game.gui.vignetteBrightness = brightness;
    }
}
