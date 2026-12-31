package dev.mce2e.v1_15_2.game.server.mixin;

class ServerLevelMixinMethods {
    @org.spongepowered.asm.mixin.Unique
    private static Iterable<Entity> mce2e$entities(ServerLevel level) {
        return level.getEntities(null, entity -> true);
    }
}
