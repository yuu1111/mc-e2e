package dev.mce2e.v1_13_2.game.client;

class NavigationMethods {
    private static boolean stopped(LocalPlayer player) {
        return player.motionX * player.motionX + player.motionZ * player.motionZ < 0.001;
    }

    private boolean standable(BlockPos pos) {
        return level.isValid(pos) && level.isBlockLoaded(pos) && level.getWorldBorder().contains(pos)
                && level.getBlockState(pos.below()).isTopSolid()
                && level.getFluidState(pos).isEmpty() && clear(pos, 1.8);
    }
}
