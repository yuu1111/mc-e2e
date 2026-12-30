package dev.mce2e.sim;

import dev.mce2e.testmod.machine.MachineState;
import java.lang.management.ManagementFactory;

public final class MachineExample {
    public static void main(String[] args) {
        long entered = System.currentTimeMillis();
        long start = System.nanoTime();
        var initial = MachineState.IDLE.control("slider", 4).orElseThrow()
                .control("scroll", 2).orElseThrow().control("power", 1).orElseThrow();
        var host = new SimHost<>(initial, MachineState::tick);
        long ready = System.nanoTime();
        var result = host.advance(10);
        long done = System.nanoTime();
        if (!result.equals(new MachineState(40, 10, 4, 2, false))) throw new AssertionError(result);
        long startup = entered - ManagementFactory.getRuntimeMXBean().getStartTime();
        System.out.printf("jvmToMainMs=%d setupNs=%d advanceNs=%d ticks=%d %s%n",
                startup, ready - start, done - ready, host.ticks(), result);
    }
}
