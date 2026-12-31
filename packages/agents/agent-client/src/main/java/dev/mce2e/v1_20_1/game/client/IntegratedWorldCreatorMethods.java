package dev.mce2e.v1_20_1.game.client;

class IntegratedWorldCreatorMethods {
    private void createWorld(String name, LevelSettings settings, long seed, boolean structures, boolean bonusChest,
                             WorldType type, TitleScreen title) {
        WorldOptions options = new WorldOptions(seed, structures, bonusChest);
        minecraft.createWorldOpenFlows().createFreshLevel(name, settings, options,
                registries -> dimensions(registries, preset(type), type == WorldType.VOID));
    }
}
