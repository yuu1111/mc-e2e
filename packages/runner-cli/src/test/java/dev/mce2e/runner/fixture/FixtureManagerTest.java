package dev.mce2e.runner.fixture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mce2e.runner.runtime.ProfileManager;
import dev.mce2e.runner.runtime.RunnerOptions;
import dev.mce2e.scenario.fixture.WorldFixture;
import dev.mce2e.scenario.fixture.WorldFixtureParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FixtureManagerTest {
    @TempDir
    Path tempDir;

    @Test
    void copiesTemplateWorldIntoProfileAndUsesQuickPlay() throws Exception {
        Path repo = createRepo();
        Path template = repo.resolve("packages/scenario/fixtures/templates/void");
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
        Files.writeString(world.resolve("level.dat"), "played");
        FixtureManager.persistExisting(prepared);
        assertEquals("level", Files.readString(template.resolve("level.dat")));
    }

    @Test
    void existingWorldChangesAreCopiedBackToTheSource() throws Exception {
        Path repo = createRepo();
        Path source = repo.resolve("saves/old");
        Files.createDirectories(source);
        Files.writeString(source.resolve("level.dat"), "level");
        Files.writeString(source.resolve("data.txt"), "before");
        FixtureManager.PreparedFixture prepared = prepareExisting(repo);
        assertEquals("old-copy", prepared.quickPlayWorld());
        Path profileWorld = tempDir.resolve("profile/client/saves/old-copy");
        assertEquals("before", Files.readString(profileWorld.resolve("data.txt")));
        Files.writeString(profileWorld.resolve("data.txt"), "after");
        FixtureManager.persistExisting(prepared);
        assertEquals("after", Files.readString(source.resolve("data.txt")));
        assertEquals("level", Files.readString(source.resolve("level.dat")));
        assertFalse(Files.exists(ExistingWorldJournal.journalPath(source)));
        assertFalse(Files.exists(ExistingWorldJournal.backupPath(source)));
    }

    @Test
    void missingProfileLevelCannotReplaceExistingSave() throws Exception {
        Path repo = createRepo();
        Path source = Files.createDirectories(repo.resolve("saves/old"));
        Files.writeString(source.resolve("level.dat"), "original");
        var prepared = prepareExisting(repo);
        Files.delete(prepared.profileWorldDir().resolve("level.dat"));
        assertThrows(IOException.class, () -> FixtureManager.persistExisting(prepared));
        assertEquals("original", Files.readString(source.resolve("level.dat")));
    }

    @Test
    void preparedJournalArchivesProfileChangesWithoutChangingSource() throws Exception {
        Path repo = createRepo();
        Path source = repo.resolve("saves/old");
        Files.createDirectories(source);
        Files.writeString(source.resolve("level.dat"), "level");
        Files.writeString(source.resolve("data.txt"), "before");
        Path profileDir = tempDir.resolve("old-profile");
        Path profileWorld = profileDir.resolve("client/saves/old-copy");
        Files.createDirectories(profileWorld);
        Files.writeString(profileWorld.resolve("level.dat"), "level");
        Files.writeString(profileWorld.resolve("data.txt"), "after");
        Path backup = ExistingWorldJournal.backupPath(source);
        Files.createDirectories(backup);
        Files.writeString(backup.resolve("level.dat"), "level");
        Files.writeString(backup.resolve("data.txt"), "before");
        ExistingWorldJournal.write(ExistingWorldJournal.journalPath(source), repo, "prepared", source, backup, profileWorld, null);

        FixtureManager.recoverExisting(source, repo);

        assertEquals("before", Files.readString(source.resolve("data.txt")));
        assertFalse(Files.exists(ExistingWorldJournal.journalPath(source)));
        assertFalse(Files.exists(backup));
        List<Path> recoveries = recoveryDirs(source);
        assertEquals(1, recoveries.size());
        assertEquals("after", Files.readString(recoveries.get(0).resolve("data.txt")));
    }

    @Test
    void persistingJournalRestoresBackupWhenSourceIsMissing() throws Exception {
        Path repo = createRepo();
        Path source = repo.resolve("saves/old");
        Path backup = ExistingWorldJournal.backupPath(source);
        Files.createDirectories(backup);
        Files.writeString(backup.resolve("level.dat"), "level");
        Files.writeString(backup.resolve("data.txt"), "before");
        Path profileWorld = tempDir.resolve("old-profile/client/saves/old-copy");
        Files.createDirectories(profileWorld);
        Files.writeString(profileWorld.resolve("level.dat"), "level");
        Files.writeString(profileWorld.resolve("data.txt"), "after");
        ExistingWorldJournal.write(ExistingWorldJournal.journalPath(source), repo, "persisting", source, backup, profileWorld, null);

        FixtureManager.recoverExisting(source, repo);

        assertTrue(Files.isDirectory(source));
        assertEquals("before", Files.readString(source.resolve("data.txt")));
        assertFalse(Files.exists(ExistingWorldJournal.journalPath(source)));
        assertFalse(Files.exists(backup));
        List<Path> recoveries = recoveryDirs(source);
        assertEquals(1, recoveries.size());
        assertEquals("after", Files.readString(recoveries.get(0).resolve("data.txt")));
    }

    private static List<Path> recoveryDirs(Path source) throws Exception {
        try (Stream<Path> siblings = Files.list(source.getParent())) {
            return siblings.filter(path -> path.getFileName().toString().startsWith(source.getFileName() + ".mce2e-recovery-"))
                    .toList();
        }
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
        Path template = repo.resolve("packages/scenario/fixtures/templates/fresh");
        assertEquals("level", Files.readString(template.resolve("level.dat")));
        assertEquals("keep", Files.readString(template.resolve("data/keep.dat")));
        assertFalse(Files.exists(template.resolve("players")));
        assertFalse(Files.exists(template.resolve("logs")));
        assertFalse(Files.exists(template.resolve("session.lock")));
    }

    private FixtureManager.PreparedFixture prepareExisting(Path repo) throws IOException {
        Path profileDir = tempDir.resolve("profile");
        WorldFixture fixture = WorldFixtureParser.parse("""
                {"source":"existing","worldName":"old-copy","existingWorld":"saves/old","acknowledgeDestructive":true}
                """, "test");
        return FixtureManager.prepare(fixture, options(repo, profileDir, null), ProfileManager.prepare(profileDir));
    }

    private Path createRepo() throws Exception {
        Path repo = tempDir.resolve("repo");
        Files.createDirectories(repo.resolve("packages/agents/agent-client"));
        Files.writeString(repo.resolve("settings.gradle"), "rootProject.name = 'test'\n");
        Files.writeString(repo.resolve("gradlew"), "#!/bin/sh\n");
        return repo;
    }

    private RunnerOptions options(Path repo, Path profileDir, String templateOutput) {
        return new RunnerOptions(repo, repo.resolve("scenario.json"), profileDir, tempDir.resolve("artifacts"), "test", templateOutput, false, 1000L);
    }
}
