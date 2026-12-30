package dev.mce2e.testmod.v1_21_1_fabric;

import dev.mce2e.testmod.console.LayerProbe;
import dev.mce2e.testmod.console.MeterScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

public final class LayerEvents implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        if (!LayerProbe.ENABLED) { return; }
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof MeterScreen) {
                ScreenEvents.afterRender(screen).register((target, gui, x, y, delta) -> LayerProbe.event(gui));
            }
        });
    }
}
