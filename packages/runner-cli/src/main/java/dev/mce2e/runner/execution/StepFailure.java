package dev.mce2e.runner.execution;

import java.nio.file.Path;
import java.util.Map;

public final class StepFailure extends RuntimeException {
    private final int stepIndex;
    private final String action;
    private final Path screenshotPath;
    private final Path diffPath;
    private final Map<String, Object> details;

    public StepFailure(String message, Path screenshotPath, Path diffPath, Map<String, Object> details) {
        this(-1, null, message, screenshotPath, diffPath, details);
    }

    private StepFailure(int stepIndex, String action, String message, Path screenshotPath, Path diffPath, Map<String, Object> details) {
        super(message);
        this.stepIndex = stepIndex;
        this.action = action;
        this.screenshotPath = screenshotPath;
        this.diffPath = diffPath;
        this.details = details;
    }

    public StepFailure withContext(int stepIndex, String action) {
        return new StepFailure(stepIndex, action, getMessage(), screenshotPath, diffPath, details);
    }

    public int stepIndex() {
        return stepIndex;
    }

    public String action() {
        return action;
    }

    public Path screenshotPath() {
        return screenshotPath;
    }

    public Path diffPath() {
        return diffPath;
    }

    public Map<String, Object> details() {
        return details;
    }
}
