package dev.mce2e.v1_18_2.game.client;

class GameplayMethods {
    private static Vec3 packetCoordinates(Entity target) {
        return target.getPacketCoordinates();
    }

    private InteractionResult useItemOn(BlockHitResult hit) {
        return mc.gameMode.useItemOn(player, level, HAND, hit);
    }
}
