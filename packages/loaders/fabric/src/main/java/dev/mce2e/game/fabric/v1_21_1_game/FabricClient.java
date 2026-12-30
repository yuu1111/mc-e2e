package dev.mce2e.game.fabric.v1_21_1_game;

import dev.mce2e.game.client.ClientBridge;
import net.fabricmc.api.ClientModInitializer;

public final class FabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientBridge.start();
    }
}
