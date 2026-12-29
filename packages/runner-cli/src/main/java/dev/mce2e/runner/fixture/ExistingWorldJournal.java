package dev.mce2e.runner.fixture;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

final class ExistingWorldJournal {
    private static final Gson PRETTY = new GsonBuilder().setPrettyPrinting().create();

    private ExistingWorldJournal() {}

    record Journal(String status, Path source, Path backup, Path profileWorld, Path temp) {}

    static Path journalPath(Path source) {
        return source.resolveSibling(source.getFileName() + ".mce2e-journal.json");
    }

    static Path backupPath(Path source) {
        return source.resolveSibling(source.getFileName() + ".mce2e-backup");
    }

    static void write(
            Path journalPath,
            Path repoRoot,
            String status,
            Path source,
            Path backup,
            Path profileWorld,
            Path temp
    ) throws IOException {
        JsonObject journal = new JsonObject();
        journal.addProperty("version", 1);
        journal.addProperty("status", status);
        journal.addProperty("source", displayPath(repoRoot, source));
        journal.addProperty("backup", displayPath(repoRoot, backup));
        journal.addProperty("profileWorld", displayPath(repoRoot, profileWorld));
        if (temp != null) {
            journal.addProperty("temp", displayPath(repoRoot, temp));
        }
        Files.writeString(journalPath, PRETTY.toJson(journal) + System.lineSeparator(), StandardCharsets.UTF_8);
    }

    static Journal read(Path journalPath, Path repoRoot) throws IOException {
        JsonObject journal = JsonParser.parseString(Files.readString(journalPath, StandardCharsets.UTF_8)).getAsJsonObject();
        return new Journal(
                string(journal, "status"),
                resolve(repoRoot, string(journal, "source")),
                resolve(repoRoot, string(journal, "backup")),
                resolve(repoRoot, string(journal, "profileWorld")),
                resolve(repoRoot, string(journal, "temp"))
        );
    }

    private static Path resolve(Path repoRoot, String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        Path path = Path.of(value);
        return (path.isAbsolute() ? path : repoRoot.resolve(path)).toAbsolutePath().normalize();
    }

    private static String displayPath(Path repoRoot, Path path) {
        if (path == null) {
            return null;
        }
        Path absolute = path.toAbsolutePath().normalize();
        try {
            if (absolute.startsWith(repoRoot)) {
                return repoRoot.relativize(absolute).toString().replace('\\', '/');
            }
        } catch (IllegalArgumentException ignored) {
        }
        return absolute.toString();
    }

    private static String string(JsonObject object, String name) {
        return object.has(name) && !object.get(name).isJsonNull() ? object.get(name).getAsString() : null;
    }
}
