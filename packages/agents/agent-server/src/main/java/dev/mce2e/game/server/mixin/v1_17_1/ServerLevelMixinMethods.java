package dev.mce2e.game.server.mixin.v1_17_1;

class ServerLevelMixinMethods {
    @Unique
    private static void mce2e$tickTickets(ServerChunkCache chunks, BooleanSupplier hasTime) {
        chunks.tick(hasTime);
    }
}
