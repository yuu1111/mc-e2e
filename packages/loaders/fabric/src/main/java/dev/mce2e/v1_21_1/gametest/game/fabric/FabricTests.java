package dev.mce2e.v1_21_1.gametest.game.fabric;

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
            GameTestRegistry.getAllTestFunctions().add(new TestFunction("defaultBatch", name,
                    template(name), 100, 0L, true, run));
        });
    }

    private static String template(String name) {
        return name;
    }
}
