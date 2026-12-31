package dev.mce2e.v1_21_1.game.fabric;

import dev.mce2e.game.client.ClientBridge;
import net.fabricmc.api.ClientModInitializer;

public final class FabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientBridge.start();
    }
}
