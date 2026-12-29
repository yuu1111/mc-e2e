package dev.mce2e.scenario;

import dev.mce2e.scenario.step.ScenarioStep;
import java.util.List;

public record Scenario(String name, String description, String fixture, List<ScenarioStep> steps, ServerMode serverMode) {
    public Scenario(String name, String description, String fixture, List<ScenarioStep> steps) {
        this(name, description, fixture, steps, ServerMode.INTEGRATED);
    }

    public Scenario {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name must not be blank");
        }
        if (fixture != null && fixture.isBlank()) {
            throw new IllegalArgumentException("fixture must not be blank");
        }
        serverMode = serverMode == null ? ServerMode.INTEGRATED : serverMode;
        steps = List.copyOf(steps);
        if (steps.isEmpty()) {
            throw new IllegalArgumentException("steps must not be empty");
        }
    }

    public enum ServerMode {
        INTEGRATED,
        DEDICATED;

        public static ServerMode parse(String value) {
            return switch (value) {
                case "integrated" -> INTEGRATED;
                case "dedicated" -> DEDICATED;
                default -> throw new IllegalArgumentException("server must be integrated or dedicated");
            };
        }
    }
}
