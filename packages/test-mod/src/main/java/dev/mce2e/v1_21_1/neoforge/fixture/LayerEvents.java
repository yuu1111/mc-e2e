package dev.mce2e.v1_21_1.neoforge.fixture;

import dev.mce2e.fixture.console.LayerProbe;
import dev.mce2e.fixture.console.MeterScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = TestMod.ID, dist = Dist.CLIENT)
public final class LayerEvents {
    public LayerEvents() {
        if (LayerProbe.ENABLED) { NeoForge.EVENT_BUS.addListener(LayerEvents::afterRender); }
    }

    private static void afterRender(ScreenEvent.Render.Post event) {
        if (event.getScreen() instanceof MeterScreen) { LayerProbe.event(event.getGuiGraphics()); }
    }
}
