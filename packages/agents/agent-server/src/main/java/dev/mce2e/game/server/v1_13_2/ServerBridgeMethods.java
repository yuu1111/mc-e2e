package dev.mce2e.game.server.v1_13_2;

import net.minecraft.world.storage.SessionLockException;

class ServerBridgeMethods {
    private static void setDifficulty(MinecraftServer server, String difficultyName) {
        for (Difficulty difficulty : Difficulty.values()) {
            if (difficultyName(difficulty).equals(difficultyName)) {
                server.setDifficultyForAllWorlds(difficulty);
                return;
            }
        }
        throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Unknown difficulty '" + difficultyName + "'");
    }

    private static boolean movePlayer(ServerPlayer player, ServerLevel level, double x, double y, double z, float yaw, float pitch) {
        BlockPos target = blockPosition(x, y, z);
        level.getChunk(target.getX() >> 4, target.getZ() >> 4);
        player.teleport(level, x, y, z, yaw, pitch);
        Vec3 position = player.getPositionVector();
        return player.getServerWorld() == level && position.x == x && position.y == y && position.z == z;
    }

    private static boolean entityTicking(ServerLevel level, BlockPos target) {
        return level.isChunkLoaded(target.getX() >> 4, target.getZ() >> 4);
    }

    private static Map<String, Object> save(MainThreadExecutor mainThread, MinecraftServer server) {
        return mainThread.call(() -> {
            server.getPlayerList().saveAllPlayerData();
            for (ServerLevel level : ServerBridge.levels(server)) {
                boolean disabled = level.disableLevelSaving;
                try {
                    level.disableLevelSaving = false;
                    level.saveAllChunks(true, null);
                    flushChunks(level);
                } catch (SessionLockException e) {
                    throw BridgeException.internal("World save failed: " + e.getMessage());
                } finally {
                    level.disableLevelSaving = disabled;
                }
            }
            return Map.of("saved", true);
        });
    }

    private static void flushChunks(ServerLevel level) {
        level.flushToDisk();
    }

    static String difficultyName(Difficulty difficulty) {
        return difficulty.getTranslationKey();
    }
}
