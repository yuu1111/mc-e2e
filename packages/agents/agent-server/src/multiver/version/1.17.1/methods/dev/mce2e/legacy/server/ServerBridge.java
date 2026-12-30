package dev.mce2e.legacy.server;

import dev.mce2e.legacy.server.mixin.OverworldBiomeAccess;
import net.minecraft.world.level.biome.Biomes;

class ServerBridge {
    private static Map<String, Object> save(MainThreadExecutor mainThread, MinecraftServer server) {
        return mainThread.call(() -> {
            server.getPlayerList().saveAll();
            return Map.of("saved", server.saveAllChunks(false, true, true));
        });
    }

    private static String worldType(ServerLevel level) {
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        if (generator instanceof FlatLevelSource flat) {
            net.minecraft.core.Registry<net.minecraft.world.level.biome.Biome> biomes = level.registryAccess().registryOrThrow(net.minecraft.core.Registry.BIOME_REGISTRY);
            return biomes.getResourceKey(flat.settings().getBiome()).filter(Biomes.THE_VOID::equals).isPresent() ? "void" : "flat";
        }
        if (generator instanceof NoiseBasedChunkGenerator noise) {
            if (stable(level, noise, NoiseGeneratorSettings.OVERWORLD)) {
                return noise.getBiomeSource() instanceof OverworldBiomeAccess source && source.mce2e$largeBiomes()
                        ? "large_biomes" : "normal";
            }
            if (stable(level, noise, NoiseGeneratorSettings.AMPLIFIED)) {
                return "amplified";
            }
        }
        return "custom";
    }
}
