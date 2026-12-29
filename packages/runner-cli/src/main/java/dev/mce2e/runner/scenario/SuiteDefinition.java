package dev.mce2e.runner.scenario;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mce2e.runner.report.ArtifactWriter;
import dev.mce2e.scenario.Scenario;
import dev.mce2e.scenario.fixture.WorldFixture;
import dev.mce2e.scenario.fixture.WorldFixtureParser;
import dev.mce2e.scenario.parser.ScenarioParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

public record SuiteDefinition(String name, List<Group> groups) {
    record Entry(Path path, Scenario scenario) {}

    record Group(Scenario.ServerMode serverMode, Path fixturePath, WorldFixture fixture, List<Entry> entries) {}

    public static SuiteDefinition load(Path suitePath, Path repoRoot) throws IOException {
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
        List<Group> groups = new ArrayList<>();
        Set<String> names = new HashSet<>();
        List<Entry> entries = new ArrayList<>();
        Path currentFixture = null;
        Scenario.ServerMode currentMode = null;
        for (JsonElement element : scenarioArray) {
            if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
                throw new IllegalArgumentException("Suite scenario entries must be strings");
            }
            Path scenarioPath = resolve(repoRoot, Path.of(element.getAsString()));
            if (!Files.isRegularFile(scenarioPath)) {
                throw new IllegalArgumentException("Suite scenario file not found: " + scenarioPath);
            }
            Scenario scenario = ScenarioParser.parse(scenarioPath);
            String artifactName = ArtifactWriter.sanitizeName(scenario.name()).toLowerCase(Locale.ROOT);
            if (!names.add(artifactName)) {
                throw new IllegalArgumentException("Suite has duplicate scenario name: " + scenario.name());
            }
            Path fixture = scenario.fixture() == null ? null : resolve(repoRoot, Path.of(scenario.fixture()));
            if (scenario.serverMode() == Scenario.ServerMode.DEDICATED && fixture == null) {
                throw new IllegalArgumentException("Dedicated server scenarios require a fixture: " + scenario.name());
            }
            if (!entries.isEmpty() && (currentMode != scenario.serverMode() || !Objects.equals(currentFixture, fixture))) {
                groups.add(group(currentMode, currentFixture, entries));
                entries.clear();
            }
            currentMode = scenario.serverMode();
            currentFixture = fixture;
            entries.add(new Entry(scenarioPath, scenario));
        }
        groups.add(group(currentMode, currentFixture, entries));
        return new SuiteDefinition(name, List.copyOf(groups));
    }

    private static Group group(Scenario.ServerMode mode, Path fixture, List<Entry> entries) throws IOException {
        return new Group(mode, fixture, fixture == null ? null : WorldFixtureParser.parse(fixture), List.copyOf(entries));
    }

    private static Path resolve(Path repoRoot, Path path) {
        return (path.isAbsolute() ? path : repoRoot.resolve(path)).toAbsolutePath().normalize();
    }
}
