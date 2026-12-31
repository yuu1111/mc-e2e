package dev.mce2e.v1_15_2.game.client;

class ClientBridgeMethods {
    private static void openWorld(Minecraft minecraft, TitleScreen title, String name) {
        minecraft.selectLevel(name, name, null);
    }
}
