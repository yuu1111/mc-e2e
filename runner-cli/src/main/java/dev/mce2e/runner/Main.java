package dev.mce2e.runner;

import dev.mce2e.scenario.Scenario;
import dev.mce2e.scenario.ScenarioFormatException;
import dev.mce2e.scenario.ScenarioParser;
import java.nio.file.Path;

public final class Main {
    private Main() {}

    public static void main(String[] args) {
        if (args.length == 0) {
            System.err.println(RunnerOptions.usage());
            System.exit(2);
            return;
        }
        for (String arg : args) {
            if (arg.equals("--help") || arg.equals("-h")) {
                System.out.println(RunnerOptions.usage());
                System.exit(0);
                return;
            }
        }
        RunnerOptions options;
        try {
            options = RunnerOptions.parse(args);
        } catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
            System.err.println(RunnerOptions.usage());
            System.exit(2);
            return;
        }
        Scenario scenario;
        try {
            scenario = ScenarioParser.parse(options.scenarioPath());
        } catch (ScenarioFormatException | java.io.IOException e) {
            System.err.println("Failed to load scenario: " + e.getMessage());
            System.exit(2);
            return;
        }
        int exitCode = new ScenarioRunner(options).run(scenario, options.scenarioPath());
        System.exit(exitCode);
    }
}
