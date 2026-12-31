package dev.mce2e.common.shared;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

public interface ClientHud {
    ClientHud INSTANCE = ClientHudBinding.create();

    Screen screen(Minecraft game);

    void clearToasts(Minecraft game);

    void setVignette(Minecraft game, float brightness);
}
