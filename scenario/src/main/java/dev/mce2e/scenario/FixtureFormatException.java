package dev.mce2e.scenario;

public final class FixtureFormatException extends RuntimeException {
    public FixtureFormatException(String message) {
        super(message);
    }

    public FixtureFormatException(String message, Throwable cause) {
        super(message, cause);
    }
}
