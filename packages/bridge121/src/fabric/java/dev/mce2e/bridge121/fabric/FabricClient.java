package dev.mce2e.bridge121.fabric;

import dev.mce2e.bridge121.client.ClientBridge;
import net.fabricmc.api.ClientModInitializer;

public final class FabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientBridge.start();
    }
}
