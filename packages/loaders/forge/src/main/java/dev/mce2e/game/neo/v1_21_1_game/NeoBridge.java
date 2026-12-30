package dev.mce2e.game.neo.v1_21_1_game;

import dev.mce2e.game.server.BridgeTests;
import dev.mce2e.game.server.ServerBridge;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

@Mod("mce2e121")
@net.neoforged.fml.common.EventBusSubscriber(modid = "mce2e121")
public final class NeoBridge {
    @SubscribeEvent
    public static void started(ServerStartedEvent event) {
        BridgeTests.register(suite());
        ServerBridge.start(event.getServer());
    }

    @SubscribeEvent
    public static void stopping(ServerStoppingEvent event) {
        ServerBridge.stop();
    }

    private static Class<?> suite() {
        return Mce2e121.class;
    }
}
