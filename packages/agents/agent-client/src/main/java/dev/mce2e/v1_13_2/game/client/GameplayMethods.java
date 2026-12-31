package dev.mce2e.v1_13_2.game.client;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.RayTraceFluidMode;

class GameplayMethods {
    private BlockHitResult traceBlock(Vec3 aim, BlockPos support) {
        BlockHitResult hit = level.rayTraceBlocks(eyePosition(), aim, RayTraceFluidMode.NEVER);
        if (hit == null || hit.type != HitResult.Type.BLOCK || !hit.getBlockPos().equals(support)) {
            throw new IllegalArgumentException("block_not_visible");
        }
        return hit;
    }

    private static Direction hitFace(BlockHitResult hit) {
        return hit.sideHit;
    }

    private InteractionResult useItemOn(BlockHitResult hit) {
        return mc.gameMode.processRightClickBlock(player, level, hit.getBlockPos(), hit.sideHit, hit.hitVec, HAND);
    }

    private static boolean spectator(Entity target) {
        return target instanceof EntityPlayer && ((EntityPlayer) target).isSpectator();
    }

    private Vec3 entityHit(Entity target) {
        Vec3 center = target.getBoundingBox().getCenter();
        HitResult hit = target.getBoundingBox().calculateIntercept(eyePosition(), center);
        return hit == null ? center : hit.hitVec;
    }

    private Iterable<Entity> entities() {
        return level.loadedEntityList;
    }

    private static Vec3 packetCoordinates(Entity target) {
        return new Vec3(target.serverPosX / 4096.0, target.serverPosY / 4096.0, target.serverPosZ / 4096.0);
    }
}
