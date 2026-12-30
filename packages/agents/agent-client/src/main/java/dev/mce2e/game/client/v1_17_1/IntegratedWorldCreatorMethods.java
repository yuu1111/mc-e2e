package dev.mce2e.game.client.v1_17_1;

import net.minecraft.world.level.biome.OverworldBiomeSource;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;

class IntegratedWorldCreatorMethods {
    private static ChunkGenerator preset(RegistryAccess registries, WorldType type, long seed) {
        Registry<net.minecraft.world.level.biome.Biome> biomes = registries.registryOrThrow(Registry.BIOME_REGISTRY);
        Registry<net.minecraft.world.level.levelgen.NoiseGeneratorSettings> noise = registries.registryOrThrow(Registry.NOISE_GENERATOR_SETTINGS_REGISTRY);
        return switch (type) {
            case NORMAL -> WorldGenSettings.makeDefaultOverworld(biomes, noise, seed);
            case LARGE_BIOMES, AMPLIFIED -> new NoiseBasedChunkGenerator(
                    new OverworldBiomeSource(seed, false, type == WorldType.LARGE_BIOMES, biomes), seed,
                    () -> noise.getOrThrow(type == WorldType.AMPLIFIED
                            ? NoiseGeneratorSettings.AMPLIFIED : NoiseGeneratorSettings.OVERWORLD));
            case FLAT, VOID -> {
                FlatLevelGeneratorSettings flat = FlatLevelGeneratorSettings.getDefault(biomes);
                yield type == WorldType.VOID ? voidSource(registries, flat) : new FlatLevelSource(flat);
            }
        };
    }

    private static FlatLevelSource voidSource(RegistryAccess registries, FlatLevelGeneratorSettings flat) {
        FlatLevelGeneratorSettings settings = flat.withLayers(List.of(new FlatLayerInfo(1, Blocks.AIR)), flat.structureSettings());
        settings.setBiome(() -> registries.registryOrThrow(Registry.BIOME_REGISTRY).getOrThrow(Biomes.THE_VOID));
        return new FlatLevelSource(settings);
    }

    private static WorldGenSettings dimensions(RegistryAccess registries, WorldType type, long seed,
                                               boolean structures, boolean bonusChest) {
        Registry<DimensionType> types = registries.registryOrThrow(Registry.DIMENSION_TYPE_REGISTRY);
        net.minecraft.core.MappedRegistry<net.minecraft.world.level.dimension.LevelStem> defaults = DimensionType.defaultDimensions(types, registries.registryOrThrow(Registry.BIOME_REGISTRY),
                registries.registryOrThrow(Registry.NOISE_GENERATOR_SETTINGS_REGISTRY), seed);
        return new WorldGenSettings(seed, structures, bonusChest,
                WorldGenSettings.withOverworld(types, defaults, preset(registries, type, seed)));
    }

    private void createWorld(String name, LevelSettings settings, long seed, boolean structures, boolean bonusChest,
                             WorldType type, TitleScreen title) {
        RegistryAccess.RegistryHolder registries = RegistryAccess.builtin();
        open(name, settings, registries, dimensions(registries, type, seed, structures, bonusChest));
    }

    private void open(String name, LevelSettings settings, RegistryAccess.RegistryHolder registries, WorldGenSettings dimensions);
}
