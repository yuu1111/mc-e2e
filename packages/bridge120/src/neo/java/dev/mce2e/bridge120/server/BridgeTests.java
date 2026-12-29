package dev.mce2e.bridge120.server;

import net.minecraft.gametest.framework.GameTestRegistry;

public final class BridgeTests {
    private BridgeTests() {}

    public static void register(Class<?> suite) {
        if (GameTestRegistry.getTestFunctionsForClassName(suite.getSimpleName()).isEmpty()) {
            GameTestRegistry.register(suite);
        }
    }
}
