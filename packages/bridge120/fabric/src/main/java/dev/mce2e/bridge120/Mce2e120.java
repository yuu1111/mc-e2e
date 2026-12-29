package dev.mce2e.bridge120;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;

public final class Mce2e120 {
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void sandFalls(GameTestHelper helper) {
        Sand.falls(helper);
    }
}