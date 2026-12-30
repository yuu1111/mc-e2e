package dev.mce2e.game.v1_20_1_tests;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.gametest.GameTestHolder;

@Mod("mce2e120")
@GameTestHolder("mce2e120")
public final class Mce2e120 {
    @GameTest(template = "empty")
    public void sandFalls(GameTestHelper helper) {
        Sand.falls(helper);
    }
}
