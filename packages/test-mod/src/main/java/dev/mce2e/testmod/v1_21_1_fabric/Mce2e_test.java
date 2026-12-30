package dev.mce2e.testmod.v1_21_1_fabric;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;

public final class Mce2e_test {
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void machine(GameTestHelper helper) {
        MachineGameTest.run(helper, TestMod.MACHINE);
    }
}
