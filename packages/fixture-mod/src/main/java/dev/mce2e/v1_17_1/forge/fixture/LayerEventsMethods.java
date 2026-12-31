package dev.mce2e.v1_17_1.forge.fixture;

import net.minecraftforge.client.event.GuiScreenEvent;

class LayerEventsMethods {
    @SubscribeEvent
    public static void afterRender(GuiScreenEvent.DrawScreenEvent.Post event) {
        if (LayerProbe.ENABLED && event.getGui() instanceof MeterScreen) {
            LayerProbe.event(event.getMatrixStack());
        }
    }
}
