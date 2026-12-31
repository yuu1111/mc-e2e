package dev.mce2e.v1_11_2.game.server;

class ServerBridgeMethods {
    static ServerLevel overworld(MinecraftServer server) {
        return server.worldServerForDimension(0);
    }

    private static void loadDestination(ServerLevel level, BlockPos target) {
        level.getChunkFromChunkCoords(target.getX() >> 4, target.getZ() >> 4);
    }

    private static void flushChunks(ServerLevel level) {
        level.saveChunkData();
    }
}
