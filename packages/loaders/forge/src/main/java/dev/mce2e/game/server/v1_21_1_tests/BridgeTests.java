package dev.mce2e.game.server.v1_21_1_tests;

import net.minecraft.gametest.framework.GameTestRegistry;

public final class BridgeTests {
    private BridgeTests() {}

    public static void register(Class<?> suite) {
        if (!GameTestRegistry.getTestFunctionsForClassName(suite.getSimpleName()).iterator().hasNext()) {
            GameTestRegistry.register(suite);
        }
    }
}
