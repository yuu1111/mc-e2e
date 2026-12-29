package dev.mce2e.runner.execution;

import dev.mce2e.runner.runtime.ProcessDiagnostics;
import java.util.Map;
import java.util.function.BooleanSupplier;

public final class ConditionPoller {
    public static final long DEFAULT_INTERVAL_MS = 200L;

    private ConditionPoller() {}

    public static void await(String description, long timeoutMs, BooleanSupplier condition) {
        await(description, timeoutMs, DEFAULT_INTERVAL_MS, condition);
    }

    public static void await(String description, long timeoutMs, long intervalMs, BooleanSupplier condition) {
        await(description, timeoutMs, intervalMs, condition, null);
    }

    static void await(String description, long timeoutMs, long intervalMs, BooleanSupplier condition,
                      Map<String, Object> details) {
        long deadline = System.nanoTime() + timeoutMs * 1_000_000L;
        while (true) {
            ProcessDiagnostics.check();
            if (condition.getAsBoolean()) {
                return;
            }
            if (System.nanoTime() >= deadline) {
                ProcessDiagnostics.check();
                throw new StepFailure("Timed out after " + timeoutMs + " ms waiting for " + description, null, null,
                        details == null || details.isEmpty() ? null : details);
            }
            try {
                Thread.sleep(intervalMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new StepFailure("Interrupted while waiting for " + description, null, null, null);
            }
        }
    }
}
