package dev.mce2e.runner.scenario;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mce2e.runner.runtime.RunnerOptions;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SuiteRunnerTest {
    @TempDir Path repo;

    @Test
    void reusesOnlyAdjacentScenariosWithTheSameResolvedFixtureAndMode() throws IOException {
        fixture("a.json");
        fixture("b.json");
        SuiteDefinition suite = load(
                scenario("first", "a.json", "integrated"),
                scenario("second", "./a.json", "integrated"),
                scenario("third", "a.json", "dedicated"),
                scenario("fourth", "b.json", "dedicated"),
                scenario("fifth", "a.json", "integrated"),
                scenario("menu", null, "integrated"));

        assertEquals(List.of(List.of("first", "second"), List.of("third"), List.of("fourth"),
                        List.of("fifth"), List.of("menu")),
                suite.groups().stream().map(group -> group.entries().stream()
                        .map(entry -> entry.scenario().name()).toList()).toList());
    }

    @Test
    void rejectsMissingDedicatedFixtureEvenAfterAValidGroup() throws IOException {
        String first = scenario("first", null, "integrated");
        String second = scenario("second", null, "dedicated");
        var failure = assertThrows(IllegalArgumentException.class, () -> load(first, second));
        assertTrue(failure.getMessage().contains("require a fixture"));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void missingTemplateFailsItsGroupAndOnlyContinuesWhenRequested(boolean proceed) throws IOException {
        fixture("a.json");
        fixture("b.json");
        SuiteDefinition suite = load(scenario("first", "a.json", "integrated"),
                scenario("second", "a.json", "integrated"), scenario("third", "b.json", "integrated"));
        Path artifacts = repo.resolve("artifacts");
        Path profile = repo.resolve("profile");
        RunnerOptions options = new RunnerOptions(repo, null, profile, artifacts, "test", null,
                false, 1000, true, repo.resolve("suite.json"), proceed, false, null, false);

        assertEquals(1, new SuiteRunner(options).run(suite));

        String report = Files.readString(artifacts.resolve("suite.json"));
        JsonObject json = JsonParser.parseString(report).getAsJsonObject();
        assertFalse(json.get("success").getAsBoolean());
        assertEquals("neoforge", json.get("loader").getAsString());
        assertEquals("direct", json.get("launchMode").getAsString());
        assertTrue(json.get("error").getAsString().contains("Template directory not found"));
        assertFalse(json.get("error").getAsString().contains(repo.toString()));
        JsonArray results = json.getAsJsonArray("scenarios");
        assertEquals(3, results.size());
        assertEquals("not-run", results.get(0).getAsJsonObject().get("status").getAsString());
        assertEquals("not-run", results.get(1).getAsJsonObject().get("status").getAsString());
        assertEquals(proceed ? "not-run" : "skipped", results.get(2).getAsJsonObject().get("status").getAsString());
        assertTrue(Files.isRegularFile(artifacts.resolve("groups/1/diagnostics.json")));
        assertTrue(Files.isRegularFile(profile.resolve("groups/1/profile.json")));
        assertEquals(proceed, Files.isRegularFile(artifacts.resolve("groups/2/diagnostics.json")));
        assertEquals(proceed, Files.isRegularFile(profile.resolve("groups/2/profile.json")));
    }

    @Test
    void rejectsLateGroupInputBeforePreparingFirstGroup() throws IOException {
        fixture("first-world.json");
        Path artifacts = Files.createDirectories(repo.resolve("results"));
        fixture("results/second-world.json");
        SuiteDefinition suite = load(scenario("first", "first-world.json", "integrated"),
                scenario("second", "results/second-world.json", "dedicated"));
        var options = new RunnerOptions(repo, null, repo.resolve("profile"), artifacts, "test", null,
                false, 1000, true, repo.resolve("suite.json"), true, false, null, false);
        assertEquals(2, new SuiteRunner(options).run(suite));
        assertFalse(Files.exists(options.profileDir()));
        assertFalse(Files.exists(artifacts.resolve("suite.json")));
        assertTrue(Files.exists(artifacts.resolve("second-world.json")));
    }

    private void fixture(String file) throws IOException {
        Files.writeString(repo.resolve(file), """
                {"source":"template","template":"missing","worldName":"test"}
                """);
    }

    private String scenario(String name, String fixture, String mode) throws IOException {
        JsonObject json = JsonParser.parseString("""
                {"steps":[{"action":"waitForScreen","screen":"TitleScreen"}]}
                """).getAsJsonObject();
        json.addProperty("name", name);
        json.addProperty("server", mode);
        if (fixture != null) {
            json.addProperty("fixture", fixture);
        }
        String file = name + ".json";
        Files.writeString(repo.resolve(file), json.toString());
        return file;
    }

    private SuiteDefinition load(String... files) throws IOException {
        JsonArray paths = new JsonArray();
        for (String file : files) {
            paths.add(file);
        }
        return SuiteDefinition.load(Files.writeString(repo.resolve("suite.json"), paths.toString()), repo);
    }
}
