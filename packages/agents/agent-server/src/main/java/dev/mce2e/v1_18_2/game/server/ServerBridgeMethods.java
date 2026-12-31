package dev.mce2e.v1_18_2.game.server;

class ServerBridgeMethods {
    private static boolean structures(WorldData data) {
        return generation(data).generateFeatures();
    }

    private static void perform(MinecraftServer server, CommandSourceStack source, String command) {
        server.getCommands().performCommand(source, command);
    }

    private static boolean stable(ServerLevel level, NoiseBasedChunkGenerator noise, ResourceKey<NoiseGeneratorSettings> preset) {
        return noise.stable(level.getSeed(), preset);
    }
}
