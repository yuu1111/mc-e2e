package dev.mce2e.v1_20_1.gametest.game;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;

public final class Sand {
    private Sand() {}

    public static void falls(GameTestHelper helper) {
        helper.setBlock(2, 1, 2, Blocks.STONE);
        helper.setBlock(2, 5, 2, Blocks.SAND);
        helper.succeedWhen(() -> {
            helper.assertBlockPresent(Blocks.SAND, 2, 2, 2);
            helper.assertBlockNotPresent(Blocks.SAND, 2, 5, 2);
            System.out.println("mce2e120:sand_falls passed");
        });
    }
}
