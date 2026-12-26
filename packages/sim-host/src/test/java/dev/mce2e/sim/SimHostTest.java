package dev.mce2e.sim;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class SimHostTest {
    @Test
    void predicateIsCheckedBeforeEachStepAndTimeoutLeavesTheLastState() {
        var host = new SimHost<>(2, n -> n * 2);
        assertEquals(2, host.advanceUntil(n -> n == 2, 0));
        assertThrows(IllegalStateException.class, () -> host.advanceUntil(n -> n >= 16, 2));
        assertEquals(8, host.state());
        assertEquals(2, host.ticks());
        assertEquals(16, host.advanceUntil(n -> n >= 16, 10));
        assertEquals(3, host.ticks());
    }

    @Test
    void negativeBudgetsAreRejectedEvenIfConditionAlreadyHolds() {
        var host = new SimHost<>(1, n -> n + 1);
        assertThrows(IllegalArgumentException.class, () -> host.advance(-1));
        assertThrows(IllegalArgumentException.class, () -> host.advanceUntil(n -> true, -1));
        assertEquals(1, host.advance(0));
        assertEquals(0, host.ticks());
    }
}
