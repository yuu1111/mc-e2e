package dev.mce2e.bridge121.fabric;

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
            // Vanilla prefixes annotation templates with the class name, breaking namespaced Fabric templates.
            GameTestRegistry.getAllTestFunctions().add(new TestFunction("defaultBatch", name,
                    "mce2e121:empty", 100, 0L, true, run));
        });
    }
}