package dev.mce2e.v1_16_5.game.client;

class ClientBridgeMethods {
    private static void connect(TitleScreen title, Minecraft minecraft, String address) {
        minecraft.setScreen(new ConnectScreen(title, minecraft, new ServerData(address, address, false)));
    }
}
