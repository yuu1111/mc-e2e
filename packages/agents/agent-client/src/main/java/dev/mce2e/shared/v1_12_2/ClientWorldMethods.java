package dev.mce2e.shared.v1_12_2;

import net.minecraft.util.ResourceLocation;

class ClientWorldMethods {
    public static String dimension(Minecraft game) {
        return game.level == null ? null
                : new ResourceLocation(game.level.provider.getDimensionType().getName()).toString();
    }
}
