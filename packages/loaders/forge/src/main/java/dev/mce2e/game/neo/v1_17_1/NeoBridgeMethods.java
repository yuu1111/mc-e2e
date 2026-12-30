package dev.mce2e.game.neo.v1_17_1;

import java.util.List;
import net.minecraft.gametest.framework.GameTestRegistry;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.gametest.framework.GameTestTicker;
import net.minecraft.gametest.framework.MultipleTestTracker;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Rotation;

class NeoBridgeMethods {
    @SubscribeEvent
    public static void started(ServerStartedEvent event) {
        BridgeTests.register(suite());
        MinecraftServer server = event.getServer();
        if (server.isDedicatedServer() && Boolean.getBoolean("mce2e.vanillaGameTest")) {
            runTests(server);
        } else {
            ServerBridge.start(server);
        }
    }

    private static void runTests(MinecraftServer server) {
        net.minecraft.gametest.framework.TestFunction test = GameTestRegistry.getTestFunction("mce2e120.sandfalls");
        net.minecraft.server.level.ServerLevel level = server.overworld();
        java.util.Collection<net.minecraft.gametest.framework.GameTestInfo> tests = GameTestRunner.runTests(List.of(test), level.getSharedSpawnPos().above(4),
                Rotation.NONE, level, GameTestTicker.SINGLETON, 1);
        if (tests.size() != 1) {
            throw new IllegalStateException("Expected one GameTest, got " + tests.size());
        }
        MultipleTestTracker tracker = new MultipleTestTracker(tests);
        server.addTickable(() -> {
            if (tracker.isDone()) {
                if (tracker.hasFailedRequired() || tracker.hasFailedOptional()) {
                    throw new IllegalStateException("GameTest failed: " + tracker, tests.iterator().next().getError());
                }
                System.out.println("mce2e120:tracker passed");
                server.halt(false);
            }
        });
    }
}
