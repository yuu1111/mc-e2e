package dev.mce2e.testmod.v1_21_1_neoforge;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;

@GameTestHolder(TestMod.ID)
public final class Mce2e_test {
    @GameTest(template = "empty")
    public void machine(GameTestHelper helper) {
        MachineGameTest.run(helper, TestMod.MACHINE.get());
    }
}
