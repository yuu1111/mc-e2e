package dev.mce2e.v26_4_1.server;

import dev.mce2e.server.event.ServerEvents;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;

public final class McE2EServer implements ModInitializer {
    public static final String MOD_ID = "mce2e";

    @Override
    public void onInitialize() {
        ServerLifecycle lifecycle = new ServerLifecycle();
        ServerEvents.register();
        ServerLifecycleEvents.SERVER_STARTED.register(lifecycle::start);
        ServerLifecycleEvents.SERVER_STOPPING.register(lifecycle::stop);
    }

    static String modVersion() {
        return FabricLoader.getInstance().getModContainer(MOD_ID)
                .map(container -> container.getMetadata().getVersion().getFriendlyString()).orElse("unknown");
    }
}
