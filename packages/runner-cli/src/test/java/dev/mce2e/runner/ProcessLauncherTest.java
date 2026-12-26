package dev.mce2e.runner;

import static dev.mce2e.runner.ProcessLauncher.ModSide.CLIENT;
import static dev.mce2e.runner.ProcessLauncher.ModSide.SERVER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProcessLauncherTest {
    @TempDir
    Path tempDir;

    @Test
    void externalModsAreCopiedWithoutOverwritingAnotherVersion() throws Exception {
        Path source = Files.createDirectory(tempDir.resolve("external"));
        Path game = tempDir.resolve("client");
        Files.writeString(source.resolve("notes.txt"), "ignored");
        assertThrows(IOException.class,
                () -> ProcessLauncher.installMods(source, game, CLIENT, null));
        Path jar = Files.writeString(source.resolve("example.jar"), "original");
        ProcessLauncher.installMods(source, game, CLIENT, null);
        ProcessLauncher.installMods(source, game, CLIENT, null);
        Files.writeString(jar, "updated");
        assertThrows(IOException.class,
                () -> ProcessLauncher.installMods(source, game, CLIENT, null));
        assertEquals("original", Files.readString(game.resolve("mods/example.jar")));
        assertTrue(Files.notExists(game.resolve("mods/notes.txt")));
    }

    @Test
    void sideDirectoriesAugmentSharedModsWithoutLeakingAcrossPhysicalSides() throws Exception {
        Path source = Files.createDirectory(tempDir.resolve("external"));
        Path client = tempDir.resolve("client");
        Path server = tempDir.resolve("server");
        Files.writeString(Files.createDirectory(source.resolve("client")).resolve("ui.jar"), "ui");
        ProcessLauncher.installMods(source, server, SERVER, null);
        assertTrue(Files.notExists(server.resolve("mods/ui.jar")));
        Files.writeString(source.resolve("legacy.jar"), "legacy");
        Files.writeString(Files.createDirectory(source.resolve("both")).resolve("shared.jar"), "shared");
        Files.writeString(Files.createDirectory(source.resolve("server")).resolve("world.jar"), "world");
        ProcessLauncher.installMods(source, server, SERVER, null);
        ProcessLauncher.installMods(source, client, CLIENT, null);
        for (Path game : List.of(client, server)) {
            assertEquals("legacy", Files.readString(game.resolve("mods/legacy.jar")));
            assertEquals("shared", Files.readString(game.resolve("mods/shared.jar")));
        }
        assertEquals("ui", Files.readString(client.resolve("mods/ui.jar")));
        assertEquals("world", Files.readString(server.resolve("mods/world.jar")));
        assertTrue(Files.notExists(client.resolve("mods/world.jar")));
        assertTrue(Files.notExists(server.resolve("mods/ui.jar")));
    }

    @Test
    void conflictingJarsFailBeforeCopyAndUnexpectedJarsAreNeverDeleted() throws Exception {
        Path source = Files.createDirectory(tempDir.resolve("external"));
        Path client = tempDir.resolve("client");
        Files.writeString(source.resolve("example.jar"), "first");
        Files.writeString(Files.createDirectory(source.resolve("client")).resolve("example.jar"), "second");
        assertThrows(IOException.class, () -> ProcessLauncher.installMods(source, client, CLIENT, null));
        assertTrue(Files.notExists(client.resolve("mods/example.jar")));
        Path stale = Files.writeString(Files.createDirectories(client.resolve("mods")).resolve("stale.jar"), "old");
        assertThrows(IOException.class, () -> ProcessLauncher.installMods(null, client, CLIENT, null));
        assertEquals("old", Files.readString(stale));
    }

    @Test
    void buildsClientCommandWithProfileProperties() throws Exception {
        Files.writeString(tempDir.resolve("settings.gradle"), "rootProject.name = 'test'\n");
        Files.createDirectories(tempDir.resolve("packages/agent-client"));
        Files.writeString(tempDir.resolve("gradlew"), "#!/bin/sh\n");
        Path scenario = tempDir.resolve("scenario.json");
        Files.writeString(scenario, "{}");
        RunnerOptions options = RunnerOptions.parse(new String[] {
                "run", "--scenario", scenario.toString(), "--repo-root", tempDir.toString()
        });
        var display = ProfileManager.fromEnvironment(java.util.Map.of(
                "MCE2E_WINDOW_WIDTH", "1600", "MCE2E_WINDOW_HEIGHT", "900"));
        ProfileManager.PreparedProfile profile = ProfileManager.prepare(tempDir.resolve("profile"), display);
        List<String> unix = ProcessLauncher.clientCommand(options, profile, false, null, null);
        assertTrue(unix.get(0).endsWith("gradlew"));
        assertTrue(unix.contains("--no-daemon"));
        assertTrue(unix.contains("--no-configuration-cache"));
        assertTrue(unix.contains("-Pmce2eClientGameDir=" + profile.clientGameDir().toAbsolutePath()));
        assertTrue(unix.contains("-Pmce2eWindowWidth=1600"));
        assertTrue(unix.contains("-Pmce2eWindowHeight=900"));
        assertEquals(":packages:agent-client:runClient", unix.get(unix.size() - 1));

        List<String> windows = ProcessLauncher.clientCommand(options, profile, true, null, null);
        assertEquals("cmd.exe", windows.get(0));
        assertEquals("/c", windows.get(1));
        assertTrue(windows.get(2).endsWith("gradlew.bat"));

        List<String> quickPlay = ProcessLauncher.clientCommand(options, profile, false, "mce2e-world", null);
        assertTrue(quickPlay.contains("-Pmce2eQuickPlayWorld=mce2e-world"));

        List<String> multiplayer = ProcessLauncher.clientCommand(options, profile, false, null, "127.0.0.1:25565");
        assertTrue(multiplayer.contains("-Pmce2eQuickPlayMultiplayer=127.0.0.1:25565"));

        List<String> server = ProcessLauncher.serverCommand(options, profile, false, true);
        assertTrue(server.contains("-Pmce2eServerGameDir=" + profile.serverGameDir().toAbsolutePath()));
        assertTrue(server.contains("-Pmce2eBonusChest=true"));
        assertEquals(":packages:agent-server:runServer", server.get(server.size() - 1));
    }
}
