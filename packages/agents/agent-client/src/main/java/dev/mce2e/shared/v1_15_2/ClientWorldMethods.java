package dev.mce2e.shared.v1_15_2;

import net.minecraft.world.level.dimension.DimensionType;

class ClientWorldMethods {
    public static String dimension(Minecraft game) {
        return game.level == null ? null : DimensionType.getName(game.level.getDimension().getType()).toString();
    }
}
