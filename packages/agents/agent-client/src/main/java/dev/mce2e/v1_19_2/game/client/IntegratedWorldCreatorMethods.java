package dev.mce2e.v1_19_2.game.client;

import net.minecraft.core.Registry;
import net.minecraft.world.level.levelgen.WorldGenSettings;

class IntegratedWorldCreatorMethods {
    private DataPackConfig installDataPacks(JsonObject request, Path world) {
        return stageDataPacks(request, world, DataPackConfig.DEFAULT);
    }

    private static FlatLevelSource voidSource(RegistryAccess registries, FlatLevelGeneratorSettings flat) {
        FlatLevelGeneratorSettings settings = flat.withLayers(List.of(new FlatLayerInfo(1, Blocks.AIR)),
                flat.structureOverrides());
        settings.setBiome(registries.registryOrThrow(Registry.BIOME_REGISTRY).getHolderOrThrow(Biomes.THE_VOID));
        return new FlatLevelSource(registries.registryOrThrow(Registry.STRUCTURE_SET_REGISTRY), settings);
    }

    private static WorldGenSettings dimensions(RegistryAccess registries, WorldType type, long seed,
                                               boolean structures, boolean bonusChest) {
        WorldGenSettings dimensions = registries.registryOrThrow(Registry.WORLD_PRESET_REGISTRY).getOrThrow(preset(type))
                .createWorldGenSettings(seed, structures, bonusChest);
        if (type != WorldType.VOID) {
            return dimensions;
        }
        FlatLevelGeneratorSettings flat = ((FlatLevelSource) dimensions.overworld()).settings();
        return WorldGenSettings.replaceOverworldGenerator(registries, dimensions, voidSource(registries, flat));
    }

    private void createWorld(String name, LevelSettings settings, long seed, boolean structures, boolean bonusChest,
                             WorldType type, TitleScreen title) {
        RegistryAccess registries = RegistryAccess.builtinCopy();
        open(name, settings, registries, dimensions(registries, type, seed, structures, bonusChest));
    }

    private void open(String name, LevelSettings settings, RegistryAccess registries, WorldGenSettings dimensions) {
        minecraft.createWorldOpenFlows().createFreshLevel(name, settings, registries, dimensions);
    }
}
