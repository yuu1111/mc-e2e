package dev.mce2e.legacy.client;

import net.minecraft.core.Registry;
import net.minecraft.world.level.levelgen.WorldGenSettings;

class IntegratedWorldCreator {
    private DataPackConfig installDataPacks(JsonObject request, Path world) {
        return stageDataPacks(request, world, DataPackConfig.DEFAULT);
    }

    private static WorldGenSettings dimensions(RegistryAccess registries, ResourceKey<WorldPreset> preset,
                                               boolean empty, long seed, boolean structures, boolean bonusChest) {
        WorldGenSettings dimensions = registries.registryOrThrow(Registry.WORLD_PRESET_REGISTRY).getOrThrow(preset)
                .createWorldGenSettings(seed, structures, bonusChest);
        if (!empty) {
            return dimensions;
        }
        FlatLevelGeneratorSettings flat = ((FlatLevelSource) dimensions.overworld()).settings();
        FlatLevelGeneratorSettings settings = flat.withLayers(List.of(new FlatLayerInfo(1, Blocks.AIR)),
                flat.structureOverrides());
        settings.setBiome(registries.registryOrThrow(Registry.BIOME_REGISTRY).getHolderOrThrow(Biomes.THE_VOID));
        return WorldGenSettings.replaceOverworldGenerator(registries, dimensions,
                new FlatLevelSource(registries.registryOrThrow(Registry.STRUCTURE_SET_REGISTRY), settings));
    }

    private void createWorld(String name, LevelSettings settings, long seed, boolean structures, boolean bonusChest,
                             ResourceKey<WorldPreset> preset, boolean empty, TitleScreen title) {
        RegistryAccess registries = RegistryAccess.builtinCopy();
        minecraft.createWorldOpenFlows().createFreshLevel(name, settings, registries,
                dimensions(registries, preset, empty, seed, structures, bonusChest));
    }
}
