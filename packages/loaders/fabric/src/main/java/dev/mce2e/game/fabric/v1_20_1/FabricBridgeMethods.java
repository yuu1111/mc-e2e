package dev.mce2e.game.fabric.v1_20_1;

import dev.mce2e.game.Mce2e120;

class FabricBridgeMethods {
    private static void registerTests() {
        FabricTests.register("mce2e120.sandfalls", new Mce2e120()::sandFalls);
        if (!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("fabric-gametest-api-v1")) {
            net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(server -> {
                if (!net.minecraft.SharedConstants.IS_RUNNING_IN_IDE) {
                    net.minecraft.gametest.framework.GameTestTicker.SINGLETON.tick();
                }
            });
        }
    }
}
