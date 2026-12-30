package dev.mce2e.testmod.machine;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class MachineStateTest {
    @Test
    void powerRunsExactlyTenTicksAndCannotBeRestarted() {
        var initial = MachineState.IDLE.control("slider", 4).orElseThrow()
                .control("scroll", 2).orElseThrow();
        assertEquals(initial, initial.tick());
        var state = initial.control("power", 1).orElseThrow();
        for (int tick = 1; tick <= 9; tick++) {
            state = state.tick();
            assertEquals(new MachineState(tick * 4, tick, 4, 2, true), state);
        }
        assertTrue(state.control("power", 1).isEmpty());
        var done = state.tick();
        assertEquals(new MachineState(40, 10, 4, 2, false), done);
        assertTrue(done.control("power", 1).isEmpty());
        for (int tick = 0; tick < 5; tick++) {
            done = done.tick();
            assertEquals(new MachineState(40, 10, 4, 2, false), done);
        }
    }

    @Test
    void changingLevelMidCycleOnlyAffectsRemainingTicks() {
        var saved = new MachineState(12, 3, 4, 1, true);
        var state = saved.control("slider", 10).orElseThrow();
        for (int tick = 0; tick < 7; tick++) {
            assertTrue(state.running());
            state = state.tick();
        }
        assertEquals(new MachineState(82, 10, 10, 1, false), state);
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
