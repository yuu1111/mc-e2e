package dev.mce2e.game.client.v1_19_2;

import net.minecraft.world.phys.AABB;

class GameplayMethods {
    private boolean inReach(BlockPos pos) {
        double range = mc.gameMode.getPickRange();
        return distanceToSqr(new AABB(pos)) <= range * range;
    }

    private boolean entityInReach(Entity target, boolean attack) {
        double range = mc.gameMode.hasFarPickRange() ? 6.0 : 3.0;
        return distanceToSqr(target.getBoundingBox()) <= range * range;
    }

    private double distanceToSqr(AABB box) {
        Vec3 eye = player.getEyePosition();
        double x = Math.max(0, Math.max(box.minX - eye.x, eye.x - box.maxX));
        double y = Math.max(0, Math.max(box.minY - eye.y, eye.y - box.maxY));
        double z = Math.max(0, Math.max(box.minZ - eye.z, eye.z - box.maxZ));
        return x * x + y * y + z * z;
    }

    private static boolean replaceable(BlockState state) {
        return state.getMaterial().isReplaceable();
    }
}
