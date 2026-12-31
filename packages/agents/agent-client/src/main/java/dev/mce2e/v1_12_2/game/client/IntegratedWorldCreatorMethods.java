package dev.mce2e.v1_12_2.game.client;

import net.minecraft.world.biome.Biome;

class IntegratedWorldCreatorMethods {
    private static net.minecraft.world.WorldType preset(WorldType type) {
        return switch (type) {
            case NORMAL -> net.minecraft.world.WorldType.DEFAULT;
            case FLAT, VOID -> net.minecraft.world.WorldType.FLAT;
            case LARGE_BIOMES -> net.minecraft.world.WorldType.LARGE_BIOMES;
            case AMPLIFIED -> net.minecraft.world.WorldType.AMPLIFIED;
        };
    }

    private static String dimensions(WorldType type) {
        return (type == WorldType.VOID ? voidSource() : FlatLevelGeneratorSettings.getDefaultFlatGenerator()).toString();
    }

    private static FlatLevelGeneratorSettings voidSource() {
        FlatLevelGeneratorSettings flat = new FlatLevelGeneratorSettings();
        flat.getFlatLayers().add(new FlatLayerInfo(1, Blocks.AIR));
        flat.setBiome(Biome.getIdForBiome(Biomes.VOID));
        flat.updateLayers();
        return flat;
    }

    private void createWorld(String name, LevelSettings settings, WorldType type, Difficulty difficulty,
                             boolean bonusChest, boolean allowCheats) {
        if (type == WorldType.VOID || type == WorldType.FLAT) {
            settings.setGeneratorOptions(dimensions(type));
        }
        if (bonusChest) {
            settings.enableBonusChest();
        }
        if (allowCheats) {
            settings.enableCommands();
        }
        open(name, settings, difficulty);
    }

    private void open(String name, LevelSettings settings, Difficulty difficulty) {
        Difficulty previous = minecraft.gameSettings.difficulty;
        try {
            minecraft.gameSettings.difficulty = difficulty;
            minecraft.launchIntegratedServer(name, name, settings);
        } finally {
            minecraft.gameSettings.difficulty = previous;
        }
    }
}
