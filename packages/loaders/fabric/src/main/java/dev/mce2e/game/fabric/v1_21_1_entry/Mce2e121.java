package dev.mce2e.game.fabric.v1_21_1_entry;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;

public final class Mce2e121 {
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void sandFalls(GameTestHelper helper) {
        helper.setBlock(2, 1, 2, Blocks.STONE);
        helper.setBlock(2, 5, 2, Blocks.SAND);
        helper.succeedWhen(() -> {
            helper.assertBlockPresent(Blocks.SAND, 2, 2, 2);
            helper.assertBlockNotPresent(Blocks.SAND, 2, 5, 2);
        });
    }
}
