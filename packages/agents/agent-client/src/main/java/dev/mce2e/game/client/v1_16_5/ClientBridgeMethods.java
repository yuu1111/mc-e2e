package dev.mce2e.game.client.v1_16_5;

class ClientBridgeMethods {
    private static void connect(TitleScreen title, Minecraft minecraft, String address) {
        minecraft.setScreen(new ConnectScreen(title, minecraft, new ServerData(address, address, false)));
    }
}
