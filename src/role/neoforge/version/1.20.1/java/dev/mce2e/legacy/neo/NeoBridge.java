package dev.mce2e.legacy.neo;

import dev.mce2e.legacy.Mce2e120;
import dev.mce2e.legacy.server.BridgeTests;
import dev.mce2e.legacy.server.ServerBridge;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "mce2e120")
public final class NeoBridge {
    private NeoBridge() {}

    @SubscribeEvent
    public static void started(ServerStartedEvent event) {
        BridgeTests.register(Mce2e120.class);
        ServerBridge.start(event.getServer());
    }

    @SubscribeEvent
    public static void stopping(ServerStoppingEvent event) {
        ServerBridge.stop();
    }
}
