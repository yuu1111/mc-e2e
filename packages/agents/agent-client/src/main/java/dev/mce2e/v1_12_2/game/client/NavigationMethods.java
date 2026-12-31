package dev.mce2e.v1_12_2.game.client;

import net.minecraft.util.EnumFacing;

class NavigationMethods {
    private boolean standable(BlockPos pos) {
        return level.isBlockLoaded(pos) && level.getWorldBorder().contains(pos)
                && level.isSideSolid(pos.down(), EnumFacing.UP)
                && !level.getBlockState(pos).getMaterial().isLiquid() && clear(pos, 1.8);
    }

    private boolean clear(BlockPos pos, double height) {
        double x = pos.getX(), y = pos.getY(), z = pos.getZ();
        return level.getCollisionBoxes(player, new AABB(x + 0.2, y, z + 0.2, x + 0.8, y + height, z + 0.8)).isEmpty();
    }
}
