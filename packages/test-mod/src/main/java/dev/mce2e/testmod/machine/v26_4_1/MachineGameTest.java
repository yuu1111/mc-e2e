package dev.mce2e.testmod.machine.v26_4_1;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;

final class MachineGameTest {

    static void run(GameTestHelper helper, Block block) {
        BlockPos pos = BlockPos.ZERO;
        helper.setBlock(pos, block);
        MachineEntity machine = helper.getBlockEntity(pos, MachineEntity.class);
        helper.assertValueEqual(machine.phase(), 0, "initial phase");
        helper.assertValueEqual(machine.energy(), 0, "initial energy");
        ServerPlayer player = (ServerPlayer) helper.makeMockServerPlayer(GameType.CREATIVE);
        machine.apply(player, "slider", 4);
        machine.apply(player, "power", 1);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(machine.phase(), 10, "completed phase"))
                .thenIdle(2)
                .thenExecute(() -> {
                    MachineEntity current = helper.getBlockEntity(pos, MachineEntity.class);
                    helper.assertTrue(current == machine, "machine was replaced");
                    helper.assertValueEqual(current.phase(), 10, "stopped phase");
                    helper.assertValueEqual(current.energy(), 40, "stored energy");
                })
                .thenSucceed();
    }
}
