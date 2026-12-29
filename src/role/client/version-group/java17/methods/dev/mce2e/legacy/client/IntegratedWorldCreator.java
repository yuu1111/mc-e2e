package dev.mce2e.legacy.client;

class IntegratedWorldCreator {
    private void createWorld(String name, LevelSettings settings, long seed, boolean structures, boolean bonusChest,
                             ResourceKey<WorldPreset> preset, boolean empty, TitleScreen title) {
        WorldOptions options = new WorldOptions(seed, structures, bonusChest);
        minecraft.createWorldOpenFlows().createFreshLevel(name, settings, options,
                registries -> dimensions(registries, preset, empty));
    }
}
