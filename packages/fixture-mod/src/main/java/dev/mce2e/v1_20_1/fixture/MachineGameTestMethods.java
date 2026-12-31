package dev.mce2e.v1_20_1.fixture;

import net.minecraft.world.entity.player.Player;

class MachineGameTestMethods {
    static void run(GameTestHelper helper, Block block) {
        BlockPos pos = BlockPos.ZERO;
        helper.setBlock(pos, block);
        MachineEntity machine = (MachineEntity) helper.getBlockEntity(pos);
        if (machine.phase() != 0) { helper.fail("initial phase"); }
        if (machine.energy() != 0) { helper.fail("initial energy"); }
        Player player = helper.makeMockPlayer();
        machine.apply(player, "slider", 4);
        machine.apply(player, "power", 1);
        helper.startSequence()
                .thenWaitUntil(() -> {
                    if (machine.phase() != 10) { helper.fail("completed phase"); }
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    MachineEntity current = (MachineEntity) helper.getBlockEntity(pos);
                    if (current != machine) { helper.fail("machine was replaced"); }
                    if (current.phase() != 10) { helper.fail("stopped phase"); }
                    if (current.energy() != 40) { helper.fail("stored energy"); }
                })
                .thenSucceed();
    }
}
