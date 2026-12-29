package dev.mce2e.runner.execution;

import java.util.Map;

public record StepResult(
        int index,
        String action,
        boolean success,
        long durationMs,
        String message,
        Map<String, Object> details
) {}
