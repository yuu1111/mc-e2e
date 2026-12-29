package dev.mce2e.bridge120.fabric;

import java.util.function.Consumer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestRegistry;
import net.minecraft.gametest.framework.TestFunction;

public final class FabricTests {
    private FabricTests() {}

    public static void register(String name, Consumer<GameTestHelper> run) {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            if (GameTestRegistry.findTestFunction(name).isPresent()) {
                return;
            }
            // The 1.20.1 production SNBT fallback treats a namespace colon as an invalid Windows path.
            GameTestRegistry.getAllTestFunctions().add(new TestFunction("defaultBatch", name,
                    name, 100, 0L, true, run));
        });
    }
}
