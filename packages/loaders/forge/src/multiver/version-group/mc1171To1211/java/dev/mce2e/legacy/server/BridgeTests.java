package dev.mce2e.legacy.server;

import net.minecraft.gametest.framework.GameTestRegistry;

public final class BridgeTests {
    private BridgeTests() {}

    public static void register(Class<?> suite) {
        if (!GameTestRegistry.getTestFunctionsForClassName(suite.getSimpleName()).iterator().hasNext()) {
            GameTestRegistry.register(suite);
        }
    }
}
