package dev.mce2e.legacy.neo;

import dev.mce2e.legacy.server.ServerBridge;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

@Mod("mce2e121")
public final class NeoBridge {
    public NeoBridge() {
        dev.mce2e.legacy.server.BridgeTests.register(Mce2e121.class);
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> ServerBridge.start(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> ServerBridge.stop());
    }
}
