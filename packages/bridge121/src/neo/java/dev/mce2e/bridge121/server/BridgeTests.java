package dev.mce2e.bridge121.server;

import net.minecraft.gametest.framework.GameTestRegistry;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

public final class BridgeTests {
    private BridgeTests() {}

    public static void register(Class<?> suite) {
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> {
            if (GameTestRegistry.getTestFunctionsForClassName(suite.getSimpleName()).findAny().isEmpty()) {
                GameTestRegistry.register(suite);
            }
        });
    }
}
