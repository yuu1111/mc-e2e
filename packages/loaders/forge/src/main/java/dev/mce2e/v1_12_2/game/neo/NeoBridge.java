package dev.mce2e.v1_12_2.game.neo;

import dev.mce2e.game.server.ServerBridge;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerStartedEvent;
import net.minecraftforge.fml.common.event.FMLServerStoppingEvent;

@Mod(modid = "mce2e120", name = "mc-e2e", useMetadata = true, acceptedMinecraftVersions = "[1.12.2]")
public final class NeoBridge {
    @Mod.EventHandler
    public void initialize(FMLInitializationEvent event) {
        if (event.getSide().isClient()) {
            NeoClient.setup();
        }
    }

    @Mod.EventHandler
    public void started(FMLServerStartedEvent event) {
        ServerBridge.start(FMLCommonHandler.instance().getMinecraftServerInstance());
    }

    @Mod.EventHandler
    public void stopping(FMLServerStoppingEvent event) {
        ServerBridge.stop();
    }
}
