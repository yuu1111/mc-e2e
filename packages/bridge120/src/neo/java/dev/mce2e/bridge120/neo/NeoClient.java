package dev.mce2e.bridge120.neo;

import dev.mce2e.bridge120.client.ClientBridge;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = "mce2e120", bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class NeoClient {
    private NeoClient() {}

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        ClientBridge.start();
    }
}
