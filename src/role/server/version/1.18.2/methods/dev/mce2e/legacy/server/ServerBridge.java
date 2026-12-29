package dev.mce2e.legacy.server;

class ServerBridge {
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
