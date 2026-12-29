package dev.mce2e.bridge120.neo;

import dev.mce2e.bridge120.Mce2e120;
import dev.mce2e.bridge120.server.BridgeTests;
import dev.mce2e.bridge120.server.ServerBridge;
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
