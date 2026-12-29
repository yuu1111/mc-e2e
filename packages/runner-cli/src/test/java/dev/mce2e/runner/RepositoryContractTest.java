package dev.mce2e.runner;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import dev.mce2e.runner.runtime.RunnerOptions;
import dev.mce2e.scenario.parser.ScenarioParser;
import dev.mce2e.scenario.step.ScenarioStep;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class RepositoryContractTest {
    private static final Path ROOT = Path.of(System.getProperty("mce2e.root"));

    private static String read(Path file) throws IOException {
        return Files.readString(file).replace("\r\n", "\n");
    }

    @Test
    void productionDependenciesMatchTheBuildForEveryLoaderAndVersion() throws IOException {
        Properties properties = new Properties();
        try (var file = Files.newBufferedReader(ROOT.resolve("gradle.properties"))) {
            properties.load(file);
        }
        String script = "scripts/prepare-production.py";
        assertEquals(properties.getProperty("fabric_loader"), extract(script, "(?m)^FABRIC_LOADER = \"([^\"]+)\"$"));
        var releases = Pattern.compile("(?s)(CURRENT|LEGACY|BRIDGE120) = Release[(](.*?)[)]").matcher(read(ROOT.resolve(script)));
        var versions = new java.util.HashSet<String>();
        while (releases.find()) {
            var values = Pattern.compile("\"([^\"]+)\"").matcher(releases.group(2)).results().map(m -> m.group(1)).toList();
            String mc = values.get(0);
            if (releases.group(1).equals("CURRENT")) {
                assertEquals(properties.getProperty("minecraft_version"), mc);
            }
            assertEquals(System.getProperty("mce2e." + mc + ".neoforge"), values.get(2));
            assertEquals(System.getProperty("mce2e." + mc + ".fabric"), values.get(5));
            versions.add(mc);
        }
        assertEquals(java.util.Set.of(properties.getProperty("minecraft_version"), "1.21.1", "1.20.1"), versions);
    }

    private static String extract(String path, String regex) throws IOException {
        var match = Pattern.compile(regex).matcher(read(ROOT.resolve(path)));
        if (!match.find()) throw new IllegalStateException("Missing version: " + path);
        return match.group(1);
    }

    @Test
    void externalModDownloadsPinSevenArtifactsBySha256() throws IOException {
        var files = Pattern.compile("\"([A-Za-z0-9]+)\",\\s*\"(?:client/)?([^\"/]+[.]jar)\",\\s*\"([0-9a-f]{64})\"")
                .matcher(read(ROOT.resolve("scripts/fetch-mods.py")));
        assertEquals(7, files.results().count());
    }

    @Test
    void jeiExampleChecksRecipeInputsAndOutputBeforeLookingUpUses() throws IOException {
        var backgrounds = new java.util.ArrayList<String>();
        for (var step : JsonParser.parseString(read(ROOT.resolve(
                "packages/scenario/examples/mods/jei-mekanism-integrated.json"))).getAsJsonObject().getAsJsonArray("steps")) {
            var action = step.getAsJsonObject();
            if (action.has("key") && action.get("key").getAsString().equals("u")) break;
            if (action.has("background")) backgrounds.add(action.get("background").getAsString());
        }
        assertEquals(java.util.List.of("jei:slot", "jei:output_slot"), backgrounds);
    }

    @Test
    void exampleScreenshotsHaveNoMissingOrUnusedBaselines() throws IOException {
        Path examples = ROOT.resolve("packages/scenario/examples");
        var used = new java.util.TreeSet<Path>();
        try (var scenarios = Files.walk(examples)) {
            for (Path file : scenarios.filter(p -> p.toString().endsWith(".json")).toList()) {
                var json = JsonParser.parseString(read(file));
                if (!json.isJsonObject() || !json.getAsJsonObject().has("steps")) continue;
                for (var step : ScenarioParser.parse(file).steps()) {
                    if (step instanceof ScenarioStep.ExpectScreenshot shot) {
                        used.add(ScenarioParser.snapshotDirectory(file).resolve(shot.name() + ".png"));
                    }
                }
            }
        }
        try (var files = Files.walk(examples)) {
            var present = files.filter(p -> p.toString().endsWith(".png")).collect(Collectors.toSet());
            assertEquals(used, present);
        }
    }

    @Test
    void runnerHelpIncludesAllCommandLineOptions() throws IOException {
        var options = Pattern.compile("case \"(--[a-z-]+)\"").matcher(read(ROOT.resolve(
                "packages/runner-cli/src/main/java/dev/mce2e/runner/runtime/RunnerOptions.java")));
        while (options.find()) assertTrue(RunnerOptions.usage().contains(options.group(1)), options.group(1));
    }

    @Test
    void localReadmeLinksResolve() throws IOException {
        Path file = ROOT.resolve("README.md");
        var matches = Pattern.compile("\\]\\(([^)]+)\\)").matcher(read(file));
        while (matches.find()) {
            String href = matches.group(1);
            if (href.startsWith("https://")) continue;
            String[] parts = href.split("#", 2);
            Path target = parts[0].isEmpty() ? file : file.resolveSibling(parts[0]).normalize();
            assertTrue(target.startsWith(ROOT) && Files.exists(target), href);
            if (parts.length == 2) assertTrue(read(target).contains("id=\"" + parts[1] + "\""), href);
        }
    }
}
