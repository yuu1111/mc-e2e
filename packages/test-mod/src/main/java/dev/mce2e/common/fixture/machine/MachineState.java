package dev.mce2e.common.fixture.machine;

import java.util.Optional;

public record MachineState(int energy, int phase, int level, int page, boolean running) {
    public static final MachineState IDLE = new MachineState(0, 0, 0, 0, false);

    public Optional<MachineState> control(String op, int value) {
        return switch (op) {
            case "slider" -> value >= 0 && value <= 10
                    ? Optional.of(new MachineState(energy, phase, value, page, running)) : Optional.empty();
            case "scroll" -> value >= 0 && value <= 3
                    ? Optional.of(new MachineState(energy, phase, level, value, running)) : Optional.empty();
            case "power" -> value == 1 && !running && phase < 10
                    ? Optional.of(new MachineState(energy, phase, level, page, true)) : Optional.empty();
            default -> Optional.empty();
        };
    }

    public MachineState tick() {
        if (!running) {
            return this;
        }
        return new MachineState(energy + level, phase + 1, level, page, phase + 1 < 10);
    }
}
