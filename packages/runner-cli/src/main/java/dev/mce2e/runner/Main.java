package dev.mce2e.runner;

import dev.mce2e.runner.drive.Drive;
import dev.mce2e.runner.runtime.RunnerOptions;
import dev.mce2e.runner.scenario.ScenarioRunner;
import dev.mce2e.runner.scenario.SuiteDefinition;
import dev.mce2e.runner.scenario.SuiteRunner;
import dev.mce2e.scenario.Scenario;
import dev.mce2e.scenario.fixture.FixtureFormatException;
import dev.mce2e.scenario.fixture.WorldFixture;
import dev.mce2e.scenario.fixture.WorldFixtureParser;
import dev.mce2e.scenario.parser.ScenarioFormatException;
import dev.mce2e.scenario.parser.ScenarioParser;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;

public final class Main {
    private Main() {}

    public static void main(String[] args) {
        if (args.length > 0 && args[0].equals("drive")) {
            PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
            PrintStream err = new PrintStream(System.err, true, StandardCharsets.UTF_8);
            System.exit(Drive.run(Arrays.copyOfRange(args, 1, args.length), out, err));
            return;
        }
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
        if (options.suitePath() != null) {
            SuiteDefinition suite;
            try {
                suite = SuiteDefinition.load(options.suitePath(), options.repoRoot());
            } catch (java.io.IOException | RuntimeException e) {
                System.err.println("Failed to load suite: " + e.getMessage());
                System.exit(2);
                return;
            }
            System.exit(new SuiteRunner(options).run(suite));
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
        WorldFixture fixture = null;
        if (scenario.fixture() != null) {
            Path fixturePath = Path.of(scenario.fixture());
            if (!fixturePath.isAbsolute()) {
                fixturePath = options.repoRoot().resolve(fixturePath);
            }
            fixturePath = fixturePath.toAbsolutePath().normalize();
            try {
                fixture = WorldFixtureParser.parse(fixturePath);
            } catch (FixtureFormatException | java.io.IOException e) {
                System.err.println("Failed to load fixture: " + e.getMessage());
                System.exit(2);
                return;
            }
        }
        if (scenario.serverMode() == dev.mce2e.scenario.Scenario.ServerMode.DEDICATED && fixture == null) {
            System.err.println("Dedicated server scenarios require a fixture");
            System.exit(2);
            return;
        }
        if (options.templateOutput() != null) {
            if (fixture == null || fixture.source() != WorldFixture.Source.NEW) {
                System.err.println("--template-output requires a scenario with a source=new fixture");
                System.exit(2);
                return;
            }
        }
        int exitCode = new ScenarioRunner(options).run(scenario, options.scenarioPath(), fixture);
        System.exit(exitCode);
    }
}
