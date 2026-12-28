package dev.mce2e.bridge121.fabric;

import dev.mce2e.bridge121.server.ServerBridge;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

public final class FabricBridge implements ModInitializer {
    @Override
    public void onInitialize() {
        ServerLifecycleEvents.SERVER_STARTED.register(ServerBridge::start);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> ServerBridge.stop());
    }
}
