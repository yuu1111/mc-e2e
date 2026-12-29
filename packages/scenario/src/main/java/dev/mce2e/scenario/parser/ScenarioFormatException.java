package dev.mce2e.scenario.parser;

public final class ScenarioFormatException extends RuntimeException {
    public ScenarioFormatException(String message) {
        super(message);
    }

    public ScenarioFormatException(String message, Throwable cause) {
        super(message, cause);
    }
}
