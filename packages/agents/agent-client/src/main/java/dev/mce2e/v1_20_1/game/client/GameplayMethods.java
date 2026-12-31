package dev.mce2e.v1_20_1.game.client;

class GameplayMethods {
    private boolean inReach(BlockPos pos) {
        double range = mc.gameMode.getPickRange();
        return new net.minecraft.world.phys.AABB(pos).distanceToSqr(player.getEyePosition()) <= range * range;
    }

    private boolean entityInReach(Entity target, boolean attack) {
        double range = mc.gameMode.hasFarPickRange() ? 6.0 : 3.0;
        return target.getBoundingBox().distanceToSqr(player.getEyePosition()) <= range * range;
    }
}
