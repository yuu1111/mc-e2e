package dev.mce2e.v1_21_1.game.neo;

import dev.mce2e.game.client.ClientBridge;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

@net.neoforged.fml.common.EventBusSubscriber(modid = "mce2e121", value = Dist.CLIENT)
public final class NeoClient {
    private NeoClient() {}

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        ClientBridge.start();
    }
}
