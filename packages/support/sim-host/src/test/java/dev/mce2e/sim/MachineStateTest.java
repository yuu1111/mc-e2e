package dev.mce2e.sim;

import static org.junit.jupiter.api.Assertions.*;

import dev.mce2e.testmod.machine.MachineState;
import org.junit.jupiter.api.Test;

class MachineStateTest {
    @Test
    void powerRunsExactlyTenTicksAndCannotBeRestarted() {
        var initial = MachineState.IDLE.control("slider", 4).orElseThrow()
                .control("scroll", 2).orElseThrow();
        assertEquals(initial, initial.tick());
        var host = new SimHost<>(initial.control("power", 1).orElseThrow(), MachineState::tick);
        assertEquals(new MachineState(36, 9, 4, 2, true), host.advance(9));
        assertTrue(host.state().control("power", 1).isEmpty());
        var done = new MachineState(40, 10, 4, 2, false);
        assertEquals(done, host.advance(1));
        assertTrue(done.control("power", 1).isEmpty());
        assertEquals(done, host.advance(5));
        assertEquals(15, host.ticks());
    }

    @Test
    void changingLevelMidCycleOnlyAffectsRemainingTicks() {
        var saved = new MachineState(12, 3, 4, 1, true);
        var host = new SimHost<>(saved.control("slider", 10).orElseThrow(), MachineState::tick);
        assertEquals(new MachineState(82, 10, 10, 1, false), host.advanceUntil(s -> !s.running(), 7));
        assertEquals(7, host.ticks());
    }

    @Test
    void rejectedCommandsDoNotTriggerStateChanges() {
        assertTrue(MachineState.IDLE.control("slider", 11).isEmpty());
        assertTrue(MachineState.IDLE.control("slider", -1).isEmpty());
        assertTrue(MachineState.IDLE.control("scroll", 4).isEmpty());
        assertTrue(MachineState.IDLE.control("scroll", -1).isEmpty());
        assertTrue(MachineState.IDLE.control("power", 0).isEmpty());
        assertTrue(MachineState.IDLE.control("unknown", 1).isEmpty());
    }
}
