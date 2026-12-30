package dev.mce2e.legacy.server.mixin;

class ServerLevelMixin {
    @Unique
    private static void mce2e$tickTickets(ServerChunkCache chunks, BooleanSupplier hasTime) {
        chunks.tick(hasTime);
    }
}
