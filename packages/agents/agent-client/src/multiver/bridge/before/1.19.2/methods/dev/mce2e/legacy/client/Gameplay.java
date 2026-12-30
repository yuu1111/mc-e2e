package dev.mce2e.legacy.client;

class Gameplay {
    private static Vec3 packetCoordinates(Entity target) {
        return target.getPacketCoordinates();
    }

    private InteractionResult useItemOn(BlockHitResult hit) {
        return mc.gameMode.useItemOn(player, level, HAND, hit);
    }
}
