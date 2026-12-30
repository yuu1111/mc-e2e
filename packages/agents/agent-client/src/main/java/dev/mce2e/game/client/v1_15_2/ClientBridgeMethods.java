package dev.mce2e.game.client.v1_15_2;

class ClientBridgeMethods {
    private static void openWorld(Minecraft minecraft, TitleScreen title, String name) {
        minecraft.selectLevel(name, name, null);
    }
}
