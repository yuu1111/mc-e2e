package dev.mce2e.v1_13_2.shared;

import dev.mce2e.game.client.mixin.GuiAccess;
import dev.mce2e.shared.ClientHud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;

public final class ClientHudImpl implements ClientHud {
    @Override
    public GuiScreen screen(Minecraft game) {
        return game.currentScreen;
    }

    @Override
    public void clearToasts(Minecraft game) {
        game.getToastGui().clear();
    }

    @Override
    public void setVignette(Minecraft game, float brightness) {
        ((GuiAccess) game.ingameGUI).mce2e$setVignette(brightness);
    }
}
