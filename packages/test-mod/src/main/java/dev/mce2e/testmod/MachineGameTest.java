package dev.mce2e.testmod;

import dev.mce2e.protocol.GameEvents;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;

final class MachineGameTest implements GameTestListener {
    private final MachineEntity machine;

    private MachineGameTest(MachineEntity machine) {
        this.machine = machine;
    }

    static void run(GameTestHelper helper, Block block) {
        BlockPos pos = BlockPos.ZERO;
        helper.setBlock(pos, block);
        var machine = helper.getBlockEntity(pos, MachineEntity.class);
        helper.testInfo.addListener(new MachineGameTest(machine));
        helper.assertValueEqual(machine.phase(), 0, "initial phase");
        helper.assertValueEqual(machine.energy(), 0, "initial energy");
        var player = (ServerPlayer) helper.makeMockServerPlayer(GameType.CREATIVE);
        machine.apply(player, "slider", 4);
        machine.apply(player, "power", 1);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(machine.phase(), 10, "completed phase"))
                .thenIdle(2)
                .thenExecute(() -> {
                    var current = helper.getBlockEntity(pos, MachineEntity.class);
                    helper.assertTrue(current == machine, "machine was replaced");
                    helper.assertValueEqual(current.phase(), 10, "stopped phase");
                    helper.assertValueEqual(current.energy(), 40, "stored energy");
                })
                .thenSucceed();
    }

    @Override
    public void testPassed(GameTestInfo info, GameTestRunner runner) {
        report(info, true);
    }

    @Override
    public void testFailed(GameTestInfo info, GameTestRunner runner) {
        report(info, false);
    }

    private void report(GameTestInfo info, boolean passed) {
        GameEvents.emit("mce2e_test:gametest", Map.of("test", info.getTestHolder().key().identifier().toString(),
                "passed", passed, "phase", machine.phase(), "energy", machine.energy(), "tick", info.getTick()));
    }

    @Override
    public void testStructureLoaded(GameTestInfo info) {}

    @Override
    public void testAddedForRerun(GameTestInfo old, GameTestInfo next, GameTestRunner runner) {}
}
