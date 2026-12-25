package dev.mce2e.runner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mce2e.scenario.WorldFixture;
import dev.mce2e.scenario.WorldFixtureParser;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FixtureManagerTest {
    @TempDir
    Path tempDir;

    @Test
    void copiesTemplateWorldIntoProfileAndUsesQuickPlay() throws Exception {
        Path repo = createRepo();
        Path template = repo.resolve("scenario/fixtures/templates/void");
        Files.createDirectories(template.resolve("region"));
        Files.writeString(template.resolve("level.dat"), "level");
        Files.writeString(template.resolve("region/r.0.0.mca"), "region");
        Path profileDir = tempDir.resolve("profile");
        ProfileManager.PreparedProfile profile = ProfileManager.prepare(profileDir);
        WorldFixture fixture = WorldFixtureParser.parse(
                "{\"source\":\"template\",\"worldName\":\"copied\",\"template\":\"void\"}", "test");
        FixtureManager.PreparedFixture prepared = FixtureManager.prepare(fixture, options(repo, profileDir, null), profile);
        assertEquals("copied", prepared.quickPlayWorld());
        assertNull(prepared.templateOutputDir());
        Path world = profile.clientGameDir().resolve("saves/copied");
        assertEquals("level", Files.readString(world.resolve("level.dat")));
        assertEquals("region", Files.readString(world.resolve("region/r.0.0.mca")));
    }

    @Test
    void existingWorldChangesAreCopiedBackToTheSource() throws Exception {
        Path repo = createRepo();
        Path source = repo.resolve("saves/old");
        Files.createDirectories(source);
        Files.writeString(source.resolve("level.dat"), "level");
        Files.writeString(source.resolve("data.txt"), "before");
        Path profileDir = tempDir.resolve("profile");
        ProfileManager.PreparedProfile profile = ProfileManager.prepare(profileDir);
        WorldFixture fixture = WorldFixtureParser.parse(
                "{\"source\":\"existing\",\"worldName\":\"old-copy\",\"existingWorld\":\"saves/old\",\"acknowledgeDestructive\":true}", "test");
        FixtureManager.PreparedFixture prepared = FixtureManager.prepare(fixture, options(repo, profileDir, null), profile);
        assertEquals("old-copy", prepared.quickPlayWorld());
        Path profileWorld = profile.clientGameDir().resolve("saves/old-copy");
        assertEquals("before", Files.readString(profileWorld.resolve("data.txt")));
        Files.writeString(profileWorld.resolve("data.txt"), "after");
        FixtureManager.persistExisting(prepared);
        assertEquals("after", Files.readString(source.resolve("data.txt")));
        assertEquals("level", Files.readString(source.resolve("level.dat")));
    }

    @Test
    void savedTemplateExcludesVolatileAndPlayerDirectories() throws Exception {
        Path repo = createRepo();
        Path profileDir = tempDir.resolve("profile");
        ProfileManager.PreparedProfile profile = ProfileManager.prepare(profileDir);
        WorldFixture fixture = WorldFixtureParser.parse(
                "{\"source\":\"new\",\"worldName\":\"generated\",\"generation\":{\"seed\":1,\"worldType\":\"normal\",\"structures\":true,\"bonusChest\":false,\"gameMode\":\"survival\",\"difficulty\":\"normal\",\"allowCheats\":true}}", "test");
        FixtureManager.PreparedFixture prepared = FixtureManager.prepare(fixture, options(repo, profileDir, "fresh"), profile);
        Path world = profile.clientGameDir().resolve("saves/generated");
        Files.createDirectories(world.resolve("data"));
        Files.createDirectories(world.resolve("players"));
        Files.createDirectories(world.resolve("logs"));
        Files.writeString(world.resolve("level.dat"), "level");
        Files.writeString(world.resolve("data/keep.dat"), "keep");
        Files.writeString(world.resolve("players/player.dat"), "player");
        Files.writeString(world.resolve("logs/latest.log"), "log");
        Files.writeString(world.resolve("session.lock"), "lock");
        FixtureManager.saveTemplate(prepared);
        Path template = repo.resolve("scenario/fixtures/templates/fresh");
        assertEquals("level", Files.readString(template.resolve("level.dat")));
        assertEquals("keep", Files.readString(template.resolve("data/keep.dat")));
        assertFalse(Files.exists(template.resolve("players")));
        assertFalse(Files.exists(template.resolve("logs")));
        assertFalse(Files.exists(template.resolve("session.lock")));
    }

    private Path createRepo() throws Exception {
        Path repo = tempDir.resolve("repo");
        Files.createDirectories(repo.resolve("agent-client"));
        Files.writeString(repo.resolve("settings.gradle"), "rootProject.name = 'test'\n");
        Files.writeString(repo.resolve("gradlew"), "#!/bin/sh\n");
        return repo;
    }

    private RunnerOptions options(Path repo, Path profileDir, String templateOutput) {
        return new RunnerOptions(repo, repo.resolve("scenario.json"), profileDir, tempDir.resolve("artifacts"), "test", templateOutput, false, 1000L);
    }
}
