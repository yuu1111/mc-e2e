package dev.mce2e.runner.fixture;

import dev.mce2e.runner.runtime.ProfileManager;
import dev.mce2e.runner.runtime.RunnerOptions;
import dev.mce2e.scenario.Scenario;
import dev.mce2e.scenario.fixture.WorldFixture;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

public final class FixtureManager {
    private static final Set<String> VOLATILE_TOP_LEVEL = Set.of("session.lock", "logs", "crash-reports");
    private static final Set<String> TEMPLATE_EXCLUDED_TOP_LEVEL = Set.of(
            "session.lock", "logs", "crash-reports", "level.dat_old", "players", "playerdata", "advancements", "stats"
    );

    private FixtureManager() {}

    public record PreparedFixture(
            WorldFixture fixture,
            Path profileWorldDir,
            Path existingSource,
            Path existingBackup,
            Path existingJournal,
            Path templateOutputDir,
            Scenario.ServerMode serverMode,
            Path repoRoot
    ) {
        public String quickPlayWorld() {
            return serverMode == Scenario.ServerMode.DEDICATED || fixture.source() == WorldFixture.Source.NEW
                    ? null
                    : fixture.worldName();
        }
    }

    static PreparedFixture prepare(WorldFixture fixture, RunnerOptions options, ProfileManager.PreparedProfile profile) throws IOException {
        return prepare(fixture, options, profile, Scenario.ServerMode.INTEGRATED);
    }

    public static PreparedFixture prepare(
            WorldFixture fixture,
            RunnerOptions options,
            ProfileManager.PreparedProfile profile,
            Scenario.ServerMode serverMode
    ) throws IOException {
        Path target;
        if (serverMode == Scenario.ServerMode.DEDICATED) {
            Files.createDirectories(profile.serverGameDir());
            target = profile.serverGameDir().resolve(fixture.worldName());
        } else {
            Path savesDir = profile.clientGameDir().resolve("saves");
            Files.createDirectories(savesDir);
            target = savesDir.resolve(fixture.worldName());
        }
        Path existingSource = null;
        Path existingBackup = null;
        Path existingJournal = null;
        Path templateOutputDir = null;
        switch (fixture.source()) {
            case NEW -> {
                if (options.templateOutput() != null) {
                    templateOutputDir = options.templateRoot().resolve(options.templateOutput());
                }
            }
            case TEMPLATE -> {
                Path templateSource = options.templateRoot().resolve(fixture.template());
                requireWorldDirectory(templateSource, "Template");
                copyDirectory(templateSource, target, VOLATILE_TOP_LEVEL);
            }
            case EXISTING -> {
                existingSource = resolveExisting(options.repoRoot(), fixture.existingWorld());
                requireWorldDirectory(existingSource, "Existing world");
                if (existingSource.startsWith(profile.profileDir()) || target.startsWith(existingSource)) {
                    throw new IOException("existingWorld must be outside the generated profile and must not contain the profile world: " + existingSource);
                }
                recoverExisting(existingSource, options.repoRoot());
                existingBackup = ExistingWorldJournal.backupPath(existingSource);
                existingJournal = ExistingWorldJournal.journalPath(existingSource);
                if (Files.exists(existingBackup)) {
                    ProfileManager.deleteRecursively(existingBackup);
                }
                copyDirectory(existingSource, existingBackup, VOLATILE_TOP_LEVEL);
                ExistingWorldJournal.write(existingJournal, options.repoRoot(), "prepared", existingSource, existingBackup, target, null);
                copyDirectory(existingSource, target, VOLATILE_TOP_LEVEL);
            }
        }
        FixturePacks.prepare(fixture, options.repoRoot(), profile, target, serverMode);
        return new PreparedFixture(fixture, target, existingSource, existingBackup, existingJournal, templateOutputDir, serverMode, options.repoRoot());
    }

    public static void persistExisting(PreparedFixture prepared) throws IOException {
        if (prepared == null || prepared.existingSource() == null) {
            return;
        }
        requireWorldDirectory(prepared.profileWorldDir(), "Profile world");
        Path source = prepared.existingSource();
        Path backup = prepared.existingBackup();
        Path journal = prepared.existingJournal();
        if (!Files.isDirectory(backup)) {
            copyDirectory(source, backup, VOLATILE_TOP_LEVEL);
        }
        Path temp = source.resolveSibling(source.getFileName() + ".mce2e-tmp-" + UUID.randomUUID().toString().substring(0, 8));
        try {
            copyDirectory(prepared.profileWorldDir(), temp, VOLATILE_TOP_LEVEL);
            ExistingWorldJournal.write(journal, prepared.repoRoot(), "persisting", source, backup,
                    prepared.profileWorldDir(), temp);
            ProfileManager.deleteRecursively(source);
            Files.move(temp, source, StandardCopyOption.REPLACE_EXISTING);
            ExistingWorldJournal.write(journal, prepared.repoRoot(), "complete", source, backup,
                    prepared.profileWorldDir(), temp);
            ProfileManager.deleteRecursively(backup);
            Files.deleteIfExists(journal);
        } catch (IOException e) {
            if (Files.exists(temp)) {
                ProfileManager.deleteRecursively(temp);
            }
            throw e;
        }
    }

    public static void saveTemplate(PreparedFixture prepared) throws IOException {
        if (prepared == null || prepared.templateOutputDir() == null) {
            return;
        }
        requireWorldDirectory(prepared.profileWorldDir(), "Generated world");
        replaceDirectory(prepared.profileWorldDir(), prepared.templateOutputDir(), TEMPLATE_EXCLUDED_TOP_LEVEL);
    }

    private static Path resolveExisting(Path repoRoot, String existingWorld) {
        Path path = Path.of(existingWorld);
        return (path.isAbsolute() ? path : repoRoot.resolve(path)).toAbsolutePath().normalize();
    }

    static void recoverExisting(Path source, Path repoRoot) throws IOException {
        Path journalPath = ExistingWorldJournal.journalPath(source);
        if (!Files.isRegularFile(journalPath)) {
            return;
        }
        ExistingWorldJournal.Journal journal;
        try {
            journal = ExistingWorldJournal.read(journalPath, repoRoot);
        } catch (RuntimeException e) {
            throw new IOException("Could not read existing world journal: " + e.getMessage(), e);
        }
        String status = journal.status();
        Path backup = journal.backup();
        Path profileWorld = journal.profileWorld();
        Path temp = journal.temp();
        boolean restoredFromProfile = false;
        if ("persisting".equals(status)) {
            if (backup != null && Files.isDirectory(backup)) {
                ProfileManager.deleteRecursively(source);
                Files.move(backup, source, StandardCopyOption.REPLACE_EXISTING);
            } else if (!Files.isDirectory(source)) {
                throw new IOException("Existing world is missing and its backup is unavailable: " + source);
            }
            archiveRecovery(source, profileWorld);
        } else if ("prepared".equals(status) || "running".equals(status)) {
            if (!Files.isDirectory(source)) {
                if (backup != null && Files.isDirectory(backup)) {
                    Files.move(backup, source, StandardCopyOption.REPLACE_EXISTING);
                } else if (profileWorld != null && Files.isDirectory(profileWorld)) {
                    copyDirectory(profileWorld, source, VOLATILE_TOP_LEVEL);
                    restoredFromProfile = true;
                } else {
                    throw new IOException("Existing world is missing and no backup or profile world is available: " + source);
                }
            }
            if (!restoredFromProfile) {
                archiveRecovery(source, profileWorld);
            }
        } else if (!"complete".equals(status)) {
            throw new IOException("Unknown existing world journal status: " + status);
        }
        if (temp != null) {
            ProfileManager.deleteRecursively(temp);
        }
        if (backup != null && Files.exists(backup)) {
            ProfileManager.deleteRecursively(backup);
        }
        Files.deleteIfExists(journalPath);
    }

    private static void archiveRecovery(Path source, Path profileWorld) throws IOException {
        if (profileWorld == null || !Files.isDirectory(profileWorld)) {
            return;
        }
        Path normalizedProfile = profileWorld.toAbsolutePath().normalize();
        if (normalizedProfile.equals(source.toAbsolutePath().normalize())) {
            return;
        }
        Path recovery = source.resolveSibling(source.getFileName() + ".mce2e-recovery-"
                + System.currentTimeMillis() + "-" + UUID.randomUUID().toString().substring(0, 6));
        copyDirectory(profileWorld, recovery, VOLATILE_TOP_LEVEL);
    }

    private static void requireWorldDirectory(Path directory, String label) throws IOException {
        if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException(label + " directory not found: " + directory);
        }
        if (!Files.isRegularFile(directory.resolve("level.dat"), LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException(label + " is not a Minecraft world save (level.dat missing): " + directory);
        }
    }

    private static void replaceDirectory(Path source, Path target, Set<String> excludedTopLevel) throws IOException {
        Path temp = target.resolveSibling(target.getFileName() + ".mce2e-tmp-" + UUID.randomUUID().toString().substring(0, 8));
        copyDirectory(source, temp, excludedTopLevel);
        ProfileManager.deleteRecursively(target);
        Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
    }

    private static void copyDirectory(Path source, Path target, Set<String> excludedTopLevel) throws IOException {
        Path normalizedSource = source.toAbsolutePath().normalize();
        Path normalizedTarget = target.toAbsolutePath().normalize();
        if (normalizedTarget.startsWith(normalizedSource)) {
            throw new IOException("Target directory must not be inside the source directory: " + normalizedTarget);
        }
        ProfileManager.deleteRecursively(normalizedTarget);
        Files.createDirectories(normalizedTarget);
        try (Stream<Path> paths = Files.walk(normalizedSource)) {
            for (Path path : paths.sorted().toList()) {
                Path relative = normalizedSource.relativize(path);
                if (relative.toString().isEmpty()) {
                    continue;
                }
                String first = relative.getName(0).toString();
                if (excludedTopLevel.contains(first)) {
                    continue;
                }
                if (Files.isSymbolicLink(path)) {
                    throw new IOException("Refusing to copy a linked world entry: " + relative);
                }
                Path destination = normalizedTarget.resolve(relative);
                if (Files.isDirectory(path)) {
                    Files.createDirectories(destination);
                } else {
                    Files.createDirectories(destination.getParent());
                    Files.copy(path, destination, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }
}
