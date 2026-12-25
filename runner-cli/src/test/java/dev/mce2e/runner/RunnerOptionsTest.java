package dev.mce2e.runner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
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
        assertEquals(repo.resolve("profile").toAbsolutePath(), defaults.profileDir());
        assertEquals(repo.resolve("artifacts").toAbsolutePath(), defaults.artifactsDir());
        assertFalse(defaults.updateSnapshots());
        assertEquals(RunnerOptions.DEFAULT_STARTUP_TIMEOUT_MS, defaults.startupTimeoutMs());

        RunnerOptions custom = RunnerOptions.parse(new String[] {
                "--scenario", scenario.toString(),
                "--repo-root", repo.toString(),
                "--profile-dir", "custom-profile",
                "--artifacts-dir", "custom-artifacts",
                "--update-snapshots",
                "--startup-timeout-ms", "5000"
        });
        assertTrue(custom.updateSnapshots());
        assertEquals(5000L, custom.startupTimeoutMs());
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
    }

    private Path createRepo() throws Exception {
        Files.writeString(tempDir.resolve("settings.gradle"), "rootProject.name = 'test'\n");
        Files.createDirectories(tempDir.resolve("agent-client"));
        Files.writeString(tempDir.resolve("gradlew"), "#!/bin/sh\n");
        return tempDir;
    }
}
