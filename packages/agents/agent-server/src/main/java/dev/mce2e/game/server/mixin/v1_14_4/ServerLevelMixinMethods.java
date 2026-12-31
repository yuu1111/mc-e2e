package dev.mce2e.game.server.mixin.v1_14_4;

class ServerLevelMixinMethods {
    @org.spongepowered.asm.mixin.Unique
    private static boolean mce2e$carriesPlayer(Entity entity) {
        return entity.getIndirectPassengers().stream().anyMatch(ServerPlayer.class::isInstance);
    }
}
