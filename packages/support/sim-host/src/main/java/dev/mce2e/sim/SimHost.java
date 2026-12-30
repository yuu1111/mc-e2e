package dev.mce2e.sim;

import java.util.Objects;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

public final class SimHost<S> {
    private final UnaryOperator<S> tick;
    private S state;
    private long ticks;

    public SimHost(S initial, UnaryOperator<S> tick) {
        state = Objects.requireNonNull(initial);
        this.tick = Objects.requireNonNull(tick);
    }

    public S state() { return state; }
    public long ticks() { return ticks; }

    public S advance(int count) {
        if (count < 0) {
            throw new IllegalArgumentException("count must be nonnegative");
        }
        for (int i = 0; i < count; i++) {
            step();
        }
        return state;
    }

    public S advanceUntil(Predicate<? super S> condition, int maxTicks) {
        if (maxTicks < 0) {
            throw new IllegalArgumentException("maxTicks must be nonnegative");
        }
        for (int remaining = maxTicks; !condition.test(state); remaining--) {
            if (remaining == 0) {
                throw new IllegalStateException("Condition not met after " + maxTicks + " ticks");
            }
            step();
        }
        return state;
    }

    private void step() {
        state = Objects.requireNonNull(tick.apply(state), "tick returned null");
        ticks++;
    }
}
