package dev.mce2e.runner;

import dev.mce2e.scenario.WorldFixture;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

final class FixtureManager {
    private static final Set<String> VOLATILE_TOP_LEVEL = Set.of("session.lock", "logs", "crash-reports");
    private static final Set<String> TEMPLATE_EXCLUDED_TOP_LEVEL = Set.of(
            "session.lock", "logs", "crash-reports", "level.dat_old", "players", "playerdata", "advancements", "stats"
    );

    private FixtureManager() {}

    record PreparedFixture(WorldFixture fixture, Path profileWorldDir, Path existingSource, Path templateOutputDir) {
        String quickPlayWorld() {
            return fixture.source() == WorldFixture.Source.NEW ? null : fixture.worldName();
        }
    }

    static PreparedFixture prepare(WorldFixture fixture, RunnerOptions options, ProfileManager.PreparedProfile profile) throws IOException {
        Path savesDir = profile.clientGameDir().resolve("saves");
        Files.createDirectories(savesDir);
        Path target = savesDir.resolve(fixture.worldName());
        Path existingSource = null;
        Path templateOutputDir = null;
        switch (fixture.source()) {
            case NEW -> {
                if (options.templateOutput() != null) {
                    templateOutputDir = templateRoot(options).resolve(options.templateOutput());
                }
            }
            case TEMPLATE -> {
                Path templateSource = templateRoot(options).resolve(fixture.template());
                requireWorldDirectory(templateSource, "Template");
                copyDirectory(templateSource, target, VOLATILE_TOP_LEVEL);
            }
            case EXISTING -> {
                existingSource = resolveExisting(options.repoRoot(), fixture.existingWorld());
                requireWorldDirectory(existingSource, "Existing world");
                if (existingSource.startsWith(profile.profileDir()) || target.startsWith(existingSource)) {
                    throw new IOException("existingWorld must be outside the generated profile and must not contain the profile world: " + existingSource);
                }
                copyDirectory(existingSource, target, VOLATILE_TOP_LEVEL);
            }
        }
        return new PreparedFixture(fixture, target, existingSource, templateOutputDir);
    }

    static void persistExisting(PreparedFixture prepared) throws IOException {
        if (prepared == null || prepared.existingSource() == null || !Files.isDirectory(prepared.profileWorldDir())) {
            return;
        }
        replaceDirectory(prepared.profileWorldDir(), prepared.existingSource(), VOLATILE_TOP_LEVEL);
    }

    static void saveTemplate(PreparedFixture prepared) throws IOException {
        if (prepared == null || prepared.templateOutputDir() == null) {
            return;
        }
        if (!Files.isDirectory(prepared.profileWorldDir())) {
            throw new IOException("Generated world was not found: " + prepared.profileWorldDir());
        }
        replaceDirectory(prepared.profileWorldDir(), prepared.templateOutputDir(), TEMPLATE_EXCLUDED_TOP_LEVEL);
    }

    static Path templateRoot(RunnerOptions options) {
        return options.repoRoot().resolve("scenario").resolve("fixtures").resolve("templates");
    }

    private static Path resolveExisting(Path repoRoot, String existingWorld) {
        Path path = Path.of(existingWorld);
        return (path.isAbsolute() ? path : repoRoot.resolve(path)).toAbsolutePath().normalize();
    }

    private static void requireWorldDirectory(Path directory, String label) throws IOException {
        if (!Files.isDirectory(directory)) {
            throw new IOException(label + " directory not found: " + directory);
        }
        if (!Files.isRegularFile(directory.resolve("level.dat"))) {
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
