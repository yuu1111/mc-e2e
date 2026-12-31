package dev.mce2e.v1_21_1.gametest.game.server;

import net.minecraft.gametest.framework.GameTestRegistry;

public final class BridgeTests {
    private BridgeTests() {}

    public static void register(Class<?> suite) {
        if (!GameTestRegistry.getTestFunctionsForClassName(suite.getSimpleName()).iterator().hasNext()) {
            GameTestRegistry.register(suite);
        }
    }
}
