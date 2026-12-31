package dev.mce2e.game.server.mixin.v1_14_4_fabric;

class ServerLevelMixinMethods {
    @org.spongepowered.asm.mixin.Unique
    private static void mce2e$tickCache(ServerChunkCache chunks, BooleanSupplier hasTime) {
        ((dev.mce2e.game.server.ChunkTicker) chunks).mce2e$tick(hasTime);
    }
}
