package dev.mce2e.shared;

import net.minecraft.client.Minecraft;

public final class ClientWorld {
    private ClientWorld() {}

    public static String dimension(Minecraft game) {
        return game.level == null ? null : game.level.dimension().identifier().toString();
    }

    public static boolean playerSectionReady(Minecraft game) {
        return game.player != null && SectionVisibility.INSTANCE.ready(game);
    }
}