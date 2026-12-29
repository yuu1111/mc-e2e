package dev.mce2e.runner.execution;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class ConditionPollerTest {
    @Test
    void returnsOnceConditionBecomesTrue() {
        AtomicInteger polls = new AtomicInteger();
        ConditionPoller.await("counter", 500, 5, () -> polls.incrementAndGet() >= 3);
        assertEquals(3, polls.get());
    }

    @Test
    void timesOutWhenConditionNeverBecomesTrue() {
        StepFailure failure = assertThrows(StepFailure.class,
                () -> ConditionPoller.await("never", 20, 5, () -> false));
        assertTrue(failure.getMessage().contains("Timed out after 20 ms waiting for never"));
    }
}
