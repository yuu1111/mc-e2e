package dev.mce2e.runner.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mce2e.runner.scenario.ScenarioRunner;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RunnerOptionsTest {
    @TempDir
    Path tempDir;

    @Test
    void parsesDefaultsAndFlags() throws Exception {
        Path repo = createRepo();
        Path scenario = repo.resolve("scenario.json");
        Files.writeString(scenario, "{\"steps\":[]}");
        RunnerOptions defaults = RunnerOptions.parse(new String[] {
                "run", "--scenario", scenario.toString(), "--repo-root", repo.toString()
        });
        assertEquals(scenario.toAbsolutePath(), defaults.scenarioPath());
        assertTrue(defaults.runId() != null && !defaults.runId().isBlank());
        assertEquals(repo.resolve("profile/runs").resolve(defaults.runId()).toAbsolutePath(), defaults.profileDir());
        assertEquals(repo.resolve("artifacts/runs").resolve(defaults.runId()).toAbsolutePath(), defaults.artifactsDir());
        assertFalse(defaults.updateSnapshots());
        assertFalse(defaults.gradleLaunch());
        assertEquals(RunnerOptions.Loader.NEOFORGE, defaults.loader());
        assertEquals(RunnerOptions.DEFAULT_STARTUP_TIMEOUT_MS, defaults.startupTimeoutMs());

        RunnerOptions other = RunnerOptions.parse(new String[] {
                "run", "--scenario", scenario.toString(), "--repo-root", repo.toString()
        });
        assertTrue(!defaults.runId().equals(other.runId()));
        assertTrue(!defaults.profileDir().equals(other.profileDir()));

        RunnerOptions custom = RunnerOptions.parse(new String[] {
                "--scenario", scenario.toString(),
                "--repo-root", repo.toString(),
                "--profile-dir", "custom-profile",
                "--artifacts-dir", "custom-artifacts",
                "--run-id", "test-run",
                "--template-output", "void",
                "--loader", "neoforge",
                "--gradle-launch",
                "--update-snapshots",
                "--startup-timeout-ms", "5000"
        });
        assertTrue(custom.updateSnapshots());
        assertTrue(custom.gradleLaunch());
        assertEquals(5000L, custom.startupTimeoutMs());
        assertEquals("test-run", custom.runId());
        assertEquals("void", custom.templateOutput());
        assertEquals(repo.resolve("custom-profile").toAbsolutePath(), custom.profileDir());
        assertEquals(repo.resolve("custom-artifacts").toAbsolutePath(), custom.artifactsDir());
    }

    @Test
    void rejectsMissingScenarioAndUnsafeDirectories() throws Exception {
        Path repo = createRepo();
        Path scenario = repo.resolve("scenario.json");
        Files.writeString(scenario, "{}");
        assertThrows(IllegalArgumentException.class, () -> RunnerOptions.parse(new String[] {"run"}));
        assertThrows(IllegalArgumentException.class, () -> RunnerOptions.parse(new String[] {
                "run", "--scenario", scenario.toString(), "--repo-root", repo.toString(),
                "--profile-dir", "run", "--artifacts-dir", "run/results"
        }));
        assertThrows(IllegalArgumentException.class, () -> RunnerOptions.parse(new String[] {
                "run", "--scenario", scenario.toString(), "--repo-root", repo.toString(),
                "--profile-dir", repo.toString()
        }));
        assertThrows(IllegalArgumentException.class, () -> RunnerOptions.parse(new String[] {
                "run", "--scenario", scenario.toString(), "--repo-root", repo.toString(),
                "--artifacts-dir", repo.toString()
        }));
        assertThrows(IllegalArgumentException.class, () -> RunnerOptions.parse(new String[] {
                "run", "--scenario", scenario.toString(), "--repo-root", repo.toString(),
                "--startup-timeout-ms", "0"
        }));
        assertThrows(IllegalArgumentException.class, () -> RunnerOptions.parse(new String[] {
                "run", "--scenario", scenario.toString(), "--repo-root", repo.toString(),
                "--run-id", "../bad"
        }));
        assertThrows(IllegalArgumentException.class, () -> RunnerOptions.parse(new String[] {
                "run", "--scenario", scenario.toString(), "--repo-root", repo.toString(),
                "--template-output", "../bad"
        }));
    }

    @Test
    void parsesSuiteOptions() throws Exception {
        Path repo = createRepo();
        Path suite = repo.resolve("suite.json");
        Files.writeString(suite, "{\"scenarios\":[]}");
        RunnerOptions options = RunnerOptions.parse(new String[] {
                "run-suite", "--suite", suite.toString(), "--repo-root", repo.toString(),
                "--loader", "fabric",
                "--headless", "--continue-on-failure", "--run-id", "suite-run"
        });
        assertEquals(RunnerOptions.Loader.FABRIC, options.loader());
        assertEquals(suite.toAbsolutePath(), options.suitePath());
        assertNull(options.scenarioPath());
        assertTrue(options.headless());
        assertTrue(options.continueOnFailure());
        assertNull(options.templateOutput());
    }

    @Test
    void rejectsUnknownLoaderAndConflictingLaunches() throws Exception {
        Path repo = createRepo();
        Path scenario = Files.writeString(repo.resolve("scenario.json"), "{}");
        for (var flags : List.of(
                List.of("--loader", "unknown"),
                List.of("--loader", "forge"),
                List.of("--loader", "fabric", "--gradle-launch", "--production-client", scenario.toString()),
                List.of("--production-client", repo.resolve("absent").toString(), "--loader", "fabric"))) {
            var args = new ArrayList<>(List.of("run", "--scenario", scenario.toString(), "--repo-root", repo.toString()));
            args.addAll(flags);
            var failure = assertThrows(IllegalArgumentException.class, () -> RunnerOptions.parse(args.toArray(String[]::new)));
            assertTrue(failure.getMessage().contains(flags.contains("--production-client") ? "--production-client" : "--loader"));
        }
    }

    @Test
    void rejectsConflictingOrMissingSuiteOptions() throws Exception {
        Path repo = createRepo();
        Path scenario = repo.resolve("scenario.json");
        Files.writeString(scenario, "{\"steps\":[]}");
        Path suite = repo.resolve("suite.json");
        Files.writeString(suite, "{\"scenarios\":[]}");
        assertThrows(IllegalArgumentException.class, () -> RunnerOptions.parse(new String[] {
                "run-suite", "--repo-root", repo.toString()
        }));
        assertThrows(IllegalArgumentException.class, () -> RunnerOptions.parse(new String[] {
                "run", "--scenario", scenario.toString(), "--suite", suite.toString(),
                "--repo-root", repo.toString()
        }));
        assertThrows(IllegalArgumentException.class, () -> RunnerOptions.parse(new String[] {
                "run-suite", "--suite", suite.toString(), "--repo-root", repo.toString(),
                "--template-output", "void"
        }));
        assertThrows(IllegalArgumentException.class, () -> RunnerOptions.parse(new String[] {
                "run-suite", "--suite", repo.resolve("missing.json").toString(),
                "--repo-root", repo.toString()
        }));
    }

    @Test
    void preservesExistingWorldInsideProfileBeforeCleanup() throws Exception {
        Path repo = createRepo();
        Path profile = repo.resolve("work");
        Path world = Files.createDirectories(profile.resolve("my-save"));
        Path marker = Files.writeString(world.resolve("keep"), "original");
        Path file = repo.resolve("run.json");
        var options = new RunnerOptions(repo, file, profile, repo.resolve("output"), "test", null, false, 1000);
        var scenario = dev.mce2e.scenario.parser.ScenarioParser.parse("""
                {"steps":[{"action":"waitForScreen","screen":"TitleScreen"}]}
                """, "run");
        var fixture = dev.mce2e.scenario.fixture.WorldFixtureParser.parse("""
                {"source":"existing","worldName":"save","existingWorld":"work/my-save","acknowledgeDestructive":true}
                """, "world");
        assertEquals(2, new ScenarioRunner(options).run(scenario, file, fixture));
        assertEquals("original", Files.readString(marker));
        assertFalse(Files.exists(options.artifactsDir()));
    }

    private Path createRepo() throws Exception {
        Files.writeString(tempDir.resolve("settings.gradle"), "rootProject.name = 'test'\n");
        Files.createDirectories(tempDir.resolve("packages/agents/agent-client"));
        Files.createDirectories(tempDir.resolve("packages/loaders/fabric"));
        Files.writeString(tempDir.resolve("gradlew"), "#!/bin/sh\n");
        return tempDir;
    }
}
