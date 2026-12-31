package dev.mce2e.v1_17_1.game.server.mixin;

class ServerLevelMixinMethods {
    @Unique
    private static void mce2e$tickTickets(ServerChunkCache chunks, BooleanSupplier hasTime) {
        chunks.tick(hasTime);
    }
}
