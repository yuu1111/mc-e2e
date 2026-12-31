package dev.mce2e.v1_17_1.gametest.game;

import dev.mce2e.game.server.TestArguments;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

@Mod("mce2e120")
@Mod.EventBusSubscriber(modid = "mce2e120", bus = Mod.EventBusSubscriber.Bus.MOD)
class Mce2e120Methods {
    @SubscribeEvent
    public static void setup(FMLCommonSetupEvent event) {
        event.enqueueWork(TestArguments::register);
    }
}
