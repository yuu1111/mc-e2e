package dev.mce2e.runner.fixture;

import com.google.gson.JsonArray;
import dev.mce2e.runner.runtime.GameRuntime;
import dev.mce2e.runner.runtime.ProfileManager;
import dev.mce2e.scenario.Scenario;
import dev.mce2e.scenario.fixture.WorldFixture;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipFile;

final class FixturePacks {
    private FixturePacks() {}

    static List<String> ids(List<String> paths) {
        String prefix = GameRuntime.selected() == GameRuntime.MC112 ? "" : "file/";
        return paths.stream().map(path -> prefix + Path.of(path).getFileName()).toList();
    }

    static void prepare(WorldFixture fixture, Path repo, ProfileManager.PreparedProfile profile,
                        Path world, Scenario.ServerMode mode) throws IOException {
        WorldFixture.Runtime runtime = fixture.runtime();
        if (runtime == null) {
            return;
        }
        if (!runtime.resourcePacks().isEmpty()) {
            install(repo, runtime.resourcePacks(), profile.clientGameDir().resolve("resourcepacks"));
            JsonArray selected = new JsonArray();
            ids(runtime.resourcePacks()).forEach(selected::add);
            String line = "resourcePacks:" + selected + System.lineSeparator();
            Files.writeString(profile.clientOptionsFile(), line, StandardOpenOption.APPEND);
            Files.writeString(profile.optionsFile(), line, StandardOpenOption.APPEND);
        }
        if (!runtime.dataPacks().isEmpty()) {
            Path root = fixture.source() == WorldFixture.Source.NEW && mode == Scenario.ServerMode.INTEGRATED
                    ? profile.clientGameDir() : world;
            install(repo, runtime.dataPacks(), root.resolve("datapacks"));
        }
    }

    private static void install(Path repo, List<String> paths, Path target) throws IOException {
        Path root = repo.toRealPath();
        Files.createDirectories(target);
        for (String path : paths) {
            Path source = root.resolve(path).normalize();
            if (!source.startsWith(root) || !Files.exists(source) || !source.toRealPath().startsWith(root)) {
                throw new IOException("Pack missing or outside repository: " + path);
            }
            Path destination = target.resolve(source.getFileName());
            if (Files.exists(destination, LinkOption.NOFOLLOW_LINKS) || target.toRealPath().startsWith(source.toRealPath())) {
                throw new IOException("Pack destination already exists or overlaps source: " + path);
            }
            if (Files.isDirectory(source, LinkOption.NOFOLLOW_LINKS)) {
                if (!Files.isRegularFile(source.resolve("pack.mcmeta"), LinkOption.NOFOLLOW_LINKS)) {
                    throw new IOException("Pack is missing pack.mcmeta: " + path);
                }
                try (Stream<Path> entries = Files.walk(source)) {
                    for (Path entry : (Iterable<Path>) entries::iterator) {
                        if (Files.isSymbolicLink(entry) || !entry.toRealPath().startsWith(root)
                                || (!Files.isDirectory(entry) && !Files.isRegularFile(entry))) {
                            throw new IOException("Pack contains a linked or unsupported entry: " + path);
                        }
                        Files.copy(entry, destination.resolve(source.relativize(entry)));
                    }
                }
            } else if (path.endsWith(".zip") && Files.isRegularFile(source, LinkOption.NOFOLLOW_LINKS)) {
                try (ZipFile zip = new ZipFile(source.toFile())) {
                    if (zip.getEntry("pack.mcmeta") == null) {
                        throw new IOException("Pack ZIP is missing pack.mcmeta: " + path);
                    }
                }
                Files.copy(source, destination);
            } else {
                throw new IOException("Expected a pack directory or .zip: " + path);
            }
        }
    }
}
