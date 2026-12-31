package dev.mce2e.v1_16_5.game.neo;

import dev.mce2e.game.server.ServerBridge;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.server.FMLServerStartedEvent;
import net.minecraftforge.fml.event.server.FMLServerStoppingEvent;

@Mod("mce2e120")
@Mod.EventBusSubscriber(modid = "mce2e120")
public final class NeoBridge {
    @SubscribeEvent
    public static void started(FMLServerStartedEvent event) {
        ServerBridge.start(event.getServer());
    }

    @SubscribeEvent
    public static void stopping(FMLServerStoppingEvent event) {
        ServerBridge.stop();
    }
}
