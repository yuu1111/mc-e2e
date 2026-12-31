package dev.mce2e.v26_4_1.neoforge.server;

import dev.mce2e.server.event.ServerEvents;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

@Mod(McE2EServer.MOD_ID)
public final class McE2EServer {
    public static final String MOD_ID = "mce2e_server";

    public McE2EServer(IEventBus modEventBus) {
        ServerLifecycle lifecycle = new ServerLifecycle();
        ServerEvents.register();
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> lifecycle.start(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> lifecycle.stop(event.getServer()));
    }

    static String modVersion() {
        return ModList.get().getModContainerById(MOD_ID).map(container -> container.getModInfo().getVersion().toString()).orElse("unknown");
    }
}
