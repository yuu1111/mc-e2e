package dev.mce2e.game.client.v1_15_2;

import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;

class GameplayMethods {
    private static Vec3 faceCenter(BlockPos support, Direction face) {
        return new Vec3(support.getX() + 0.5 + face.getStepX() * 0.499,
                support.getY() + 0.5 + face.getStepY() * 0.499,
                support.getZ() + 0.5 + face.getStepZ() * 0.499);
    }

    private static boolean sameBlock(BlockState current, BlockState before) {
        return current.getBlock() == before.getBlock();
    }

    private static boolean died(LivingEntity living) {
        return living.getHealth() <= 0.0F;
    }

    private static Vec3 packetCoordinates(Entity target) {
        return ClientboundMoveEntityPacket.packetToEntity(target.xp, target.yp, target.zp);
    }
}
