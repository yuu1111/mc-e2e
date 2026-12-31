package dev.mce2e.v1_20_1.neoforge.fixture;

import dev.mce2e.fixture.console.LayerProbe;
import dev.mce2e.fixture.console.MeterScreen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public final class LayerEvents {
    private LayerEvents() {}

    @SubscribeEvent
    public static void afterRender(ScreenEvent.Render.Post event) {
        if (LayerProbe.ENABLED && event.getScreen() instanceof MeterScreen) {
            LayerProbe.event(event.getGuiGraphics());
        }
    }
}
