package dev.mce2e.legacy.client;

class IntegratedWorldCreator {
    private void createWorld(String name, LevelSettings settings, WorldOptions options, ResourceKey<WorldPreset> preset,
                             boolean empty, TitleScreen title) {
        minecraft.createWorldOpenFlows().createFreshLevel(name, settings, options,
                registries -> dimensions(registries, preset, empty));
    }
}
