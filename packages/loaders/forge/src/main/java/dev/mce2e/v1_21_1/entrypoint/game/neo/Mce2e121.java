package dev.mce2e.v1_21_1.entrypoint.game.neo;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;

@GameTestHolder("mce2e121")
public final class Mce2e121 {
    @GameTest(template = "empty")
    public void sandFalls(GameTestHelper helper) {
        helper.setBlock(2, 1, 2, Blocks.STONE);
        helper.setBlock(2, 5, 2, Blocks.SAND);
        helper.succeedWhen(() -> {
            helper.assertBlockPresent(Blocks.SAND, 2, 2, 2);
            helper.assertBlockNotPresent(Blocks.SAND, 2, 5, 2);
        });
    }
}
