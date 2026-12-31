package dev.mce2e.v1_14_4.game.server.mixin;

class ServerLevelMixinMethods {
    @org.spongepowered.asm.mixin.Unique
    private static boolean mce2e$carriesPlayer(Entity entity) {
        return entity.getIndirectPassengers().stream().anyMatch(ServerPlayer.class::isInstance);
    }
}
