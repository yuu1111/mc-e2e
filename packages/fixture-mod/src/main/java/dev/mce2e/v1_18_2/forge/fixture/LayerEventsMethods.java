package dev.mce2e.v1_18_2.forge.fixture;

import net.minecraftforge.client.event.ScreenEvent;

class LayerEventsMethods {
    @SubscribeEvent
    public static void afterRender(ScreenEvent.DrawScreenEvent.Post event) {
        if (LayerProbe.ENABLED && event.getScreen() instanceof MeterScreen) {
            LayerProbe.event(event.getPoseStack());
        }
    }
}
