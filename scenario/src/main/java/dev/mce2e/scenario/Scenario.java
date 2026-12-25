package dev.mce2e.scenario;

import java.util.List;

public record Scenario(String name, String description, List<ScenarioStep> steps) {
    public Scenario {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name must not be blank");
        }
        steps = List.copyOf(steps);
        if (steps.isEmpty()) {
            throw new IllegalArgumentException("steps must not be empty");
        }
    }
}
