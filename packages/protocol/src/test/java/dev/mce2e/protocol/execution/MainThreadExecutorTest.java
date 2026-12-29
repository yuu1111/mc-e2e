package dev.mce2e.protocol.execution;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.http.BridgeException;
import java.util.concurrent.RejectedExecutionException;
import org.junit.jupiter.api.Test;

class MainThreadExecutorTest {
    @Test
    void returnsValueFromSchedulerThread() {
        MainThreadExecutor executor = new MainThreadExecutor(Runnable::run, 1000);
        assertEquals("ok", executor.call(() -> "ok"));
    }

    @Test
    void timesOutWhenSchedulerNeverRunsTask() {
        MainThreadExecutor executor = new MainThreadExecutor(runnable -> {}, 30);
        BridgeException error = assertThrows(BridgeException.class, () -> executor.call(() -> "never"));
        assertEquals(Protocol.GAME_THREAD_TIMEOUT, error.code());
        assertEquals(504, error.httpStatus());
    }

    @Test
    void reportsUnavailableWhenSchedulerRejectsTask() {
        MainThreadExecutor executor = new MainThreadExecutor(runnable -> {
            throw new RejectedExecutionException("stopping");
        }, 1000);
        BridgeException error = assertThrows(BridgeException.class, () -> executor.call(() -> "never"));
        assertEquals(Protocol.GAME_THREAD_UNAVAILABLE, error.code());
        assertEquals(503, error.httpStatus());
    }

    @Test
    void propagatesBridgeExceptionFromTask() {
        MainThreadExecutor executor = new MainThreadExecutor(Runnable::run, 1000);
        BridgeException error = assertThrows(BridgeException.class,
                () -> executor.call(() -> { throw BridgeException.unprocessable("TEST_ERROR", "bad"); }));
        assertEquals("TEST_ERROR", error.code());
        assertEquals(422, error.httpStatus());
    }

    @Test
    void propagatesRuntimeExceptionFromTask() {
        MainThreadExecutor executor = new MainThreadExecutor(Runnable::run, 1000);
        assertThrows(IllegalStateException.class, () -> executor.call(() -> { throw new IllegalStateException("boom"); }));
    }
}
