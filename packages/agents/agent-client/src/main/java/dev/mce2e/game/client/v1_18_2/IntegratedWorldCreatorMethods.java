package dev.mce2e.game.client.v1_18_2;

import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;

class IntegratedWorldCreatorMethods {
    private static ChunkGenerator preset(RegistryAccess registries, WorldType type, long seed) {
        return switch (type) {
            case NORMAL -> WorldGenSettings.makeDefaultOverworld(registries, seed);
            case LARGE_BIOMES -> WorldGenSettings.makeOverworld(registries, seed, NoiseGeneratorSettings.LARGE_BIOMES);
            case AMPLIFIED -> WorldGenSettings.makeOverworld(registries, seed, NoiseGeneratorSettings.AMPLIFIED);
            case FLAT, VOID -> {
                FlatLevelGeneratorSettings flat = FlatLevelGeneratorSettings.getDefault(
                        registries.registryOrThrow(Registry.BIOME_REGISTRY),
                        registries.registryOrThrow(Registry.STRUCTURE_SET_REGISTRY));
                yield type == WorldType.VOID ? voidSource(registries, flat)
                        : new FlatLevelSource(registries.registryOrThrow(Registry.STRUCTURE_SET_REGISTRY), flat);
            }
        };
    }

    private static WorldGenSettings dimensions(RegistryAccess registries, WorldType type, long seed,
                                               boolean structures, boolean bonusChest) {
        return new WorldGenSettings(seed, structures, bonusChest, WorldGenSettings.withOverworld(
                registries.registryOrThrow(Registry.DIMENSION_TYPE_REGISTRY),
                DimensionType.defaultDimensions(registries, seed), preset(registries, type, seed)));
    }

    private void open(String name, LevelSettings settings, RegistryAccess registries, WorldGenSettings dimensions) {
        minecraft.createLevel(name, settings, registries, dimensions);
    }
}
