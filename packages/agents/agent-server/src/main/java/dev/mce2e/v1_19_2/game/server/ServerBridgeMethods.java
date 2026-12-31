package dev.mce2e.v1_19_2.game.server;

class ServerBridgeMethods {
    private static net.minecraft.world.level.levelgen.WorldGenSettings generation(WorldData data) {
        return data.worldGenSettings();
    }

    private static BlockPos blockPosition(double x, double y, double z) {
        return new BlockPos(x, y, z);
    }

    private static boolean movePlayer(ServerPlayer player, ServerLevel level, double x, double y, double z, float yaw, float pitch) {
        player.teleportTo(level, x, y, z, yaw, pitch);
        return player.serverLevel() == level && player.getX() == x && player.getY() == y && player.getZ() == z;
    }

    private static void allowCommands(WorldData data, boolean allowCommands) {
        LevelSettings old = data.getLevelSettings();
        ((WorldSettingsAccess) data).mce2e$settings(new LevelSettings(old.levelName(), old.gameType(),
                old.hardcore(), old.difficulty(), allowCommands, data.getGameRules(), old.getDataPackConfig()));
    }
}
