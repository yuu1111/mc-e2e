package dev.mce2e.v1_20_1.neoforge.fixture;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;

@GameTestHolder(TestMod.ID)
public final class Mce2e_test {
    @GameTest(template = "empty")
    public void machine(GameTestHelper helper) {
        MachineGameTest.run(helper, TestMod.MACHINE.get());
    }
}
