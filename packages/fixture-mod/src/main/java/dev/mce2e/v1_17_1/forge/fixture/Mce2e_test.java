package dev.mce2e.v1_17_1.forge.fixture;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

public final class Mce2e_test {
    @GameTest(template = "empty")
    public void machine(GameTestHelper helper) {
        MachineGameTest.run(helper, TestMod.MACHINE.get());
    }
}
