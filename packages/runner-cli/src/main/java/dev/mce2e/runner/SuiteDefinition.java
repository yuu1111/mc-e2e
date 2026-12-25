package dev.mce2e.runner;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mce2e.scenario.Scenario;
import dev.mce2e.scenario.ScenarioParser;
import dev.mce2e.scenario.WorldFixture;
import dev.mce2e.scenario.WorldFixtureParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class SuiteDefinition {
    record Entry(Path path, Scenario scenario) {}

    private final String name;
    private final List<Entry> entries;
    private final Scenario.ServerMode serverMode;
    private final Path fixturePath;
    private final WorldFixture fixture;

    private SuiteDefinition(String name, List<Entry> entries, Scenario.ServerMode serverMode, Path fixturePath, WorldFixture fixture) {
        this.name = name;
        this.entries = entries;
        this.serverMode = serverMode;
        this.fixturePath = fixturePath;
        this.fixture = fixture;
    }

    String name() {
        return name;
    }

    List<Entry> entries() {
        return entries;
    }

    Scenario.ServerMode serverMode() {
        return serverMode;
    }

    Path fixturePath() {
        return fixturePath;
    }

    WorldFixture fixture() {
        return fixture;
    }

    static SuiteDefinition load(Path suitePath, Path repoRoot) throws IOException {
        JsonElement root = JsonParser.parseString(Files.readString(suitePath, StandardCharsets.UTF_8));
        String name;
        JsonArray scenarioArray;
        if (root.isJsonArray()) {
            name = suitePath.getFileName().toString().replaceFirst("\\.json$", "");
            scenarioArray = root.getAsJsonArray();
        } else if (root.isJsonObject()) {
            JsonObject object = root.getAsJsonObject();
            name = object.has("name") ? object.get("name").getAsString() : suitePath.getFileName().toString().replaceFirst("\\.json$", "");
            JsonElement scenariosElement = object.get("scenarios");
            if (scenariosElement == null || !scenariosElement.isJsonArray()) {
                throw new IllegalArgumentException("Suite must contain a scenarios array");
            }
            scenarioArray = scenariosElement.getAsJsonArray();
        } else {
            throw new IllegalArgumentException("Suite must be a JSON object or array");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Suite name must not be blank");
        }
        if (scenarioArray.isEmpty()) {
            throw new IllegalArgumentException("Suite must contain at least one scenario");
        }
        List<Entry> entries = new ArrayList<>();
        Set<String> names = new HashSet<>();
        Scenario.ServerMode serverMode = null;
        Path commonFixturePath = null;
        boolean sawFixture = false;
        boolean sawNoFixture = false;
        for (JsonElement element : scenarioArray) {
            if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
                throw new IllegalArgumentException("Suite scenario entries must be strings");
            }
            Path scenarioPath = resolve(repoRoot, Path.of(element.getAsString()));
            if (!Files.isRegularFile(scenarioPath)) {
                throw new IllegalArgumentException("Suite scenario file not found: " + scenarioPath);
            }
            Scenario scenario = ScenarioParser.parse(scenarioPath);
            if (!names.add(scenario.name())) {
                throw new IllegalArgumentException("Suite has duplicate scenario name: " + scenario.name());
            }
            if (serverMode == null) {
                serverMode = scenario.serverMode();
            } else if (serverMode != scenario.serverMode()) {
                throw new IllegalArgumentException("Suite scenarios must use the same server mode");
            }
            if (scenario.fixture() == null) {
                sawNoFixture = true;
            } else {
                Path fixturePath = resolve(repoRoot, Path.of(scenario.fixture()));
                if (commonFixturePath == null) {
                    commonFixturePath = fixturePath;
                } else if (!commonFixturePath.equals(fixturePath)) {
                    throw new IllegalArgumentException("Suite scenarios must use the same fixture");
                }
                sawFixture = true;
            }
            if (sawFixture && sawNoFixture) {
                throw new IllegalArgumentException("Suite scenarios must either all declare a fixture or all omit it");
            }
            entries.add(new Entry(scenarioPath, scenario));
        }
        if (serverMode == Scenario.ServerMode.DEDICATED && commonFixturePath == null) {
            throw new IllegalArgumentException("Dedicated server scenarios require a fixture");
        }
        WorldFixture fixture = commonFixturePath == null ? null : WorldFixtureParser.parse(commonFixturePath);
        return new SuiteDefinition(name, entries, serverMode, commonFixturePath, fixture);
    }

    private static Path resolve(Path repoRoot, Path path) {
        return (path.isAbsolute() ? path : repoRoot.resolve(path)).toAbsolutePath().normalize();
    }
}
