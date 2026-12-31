package dev.mce2e.runner;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import dev.mce2e.runner.runtime.RunnerOptions;
import dev.mce2e.scenario.fixture.WorldFixtureParser;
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
        Properties catalog = new Properties();
        try (var file = Files.newBufferedReader(Path.of(System.getProperty("mce2e.catalog")))) {
            catalog.load(file);
        }
        assertEquals(properties.getProperty("fabric_loader"), catalog.getProperty("fabric.loader"));
        var releases = Pattern.compile("(?m)^(CURRENT|MC_[0-9]+_[0-9]+_[0-9]+) = Release[(]\\s*\"([^\"]+)\"")
                .matcher(read(ROOT.resolve("scripts/production/releases.py")));
        var versions = new java.util.HashSet<String>();
        while (releases.find()) {
            String mc = releases.group(2);
            if (releases.group(1).equals("CURRENT")) {
                assertEquals(properties.getProperty("minecraft_version"), mc);
            } else {
                assertEquals("MC_" + mc.replace('.', '_'), releases.group(1));
            }
            String loader = catalog.getProperty(mc + ".forgeLoader");
            assertEquals(System.getProperty("mce2e." + mc + "." + loader), catalog.getProperty(mc + ".forgeModule").split(":")[2]);
            assertEquals(System.getProperty("mce2e." + mc + ".fabric"), catalog.getProperty(mc + ".fabricApi"));
            versions.add(mc);
        }
        assertNull(System.getProperty("mce2e.1.11.2.fabric"));
        assertNull(catalog.getProperty("1.11.2.fabricApi"));
        assertNull(System.getProperty("mce2e.1.12.2.fabric"));
        assertNull(catalog.getProperty("1.12.2.fabricApi"));
        assertNull(System.getProperty("mce2e.1.13.2.fabric"));
        assertNull(catalog.getProperty("1.13.2.fabricApi"));
        assertEquals(java.util.Set.of(properties.getProperty("minecraft_version"), "1.21.1", "1.20.1", "1.19.2", "1.18.2", "1.17.1", "1.16.5", "1.15.2", "1.14.4", "1.13.2", "1.12.2", "1.11.2"), versions);
    }

    @Test
    void externalModDownloadsPinAllArtifactsBySha256() throws IOException {
        var files = Pattern.compile("\"([A-Za-z0-9]+)\",\\s*\"(?:client/)?([^\"/]+[.]jar)\",\\s*\"([0-9a-f]{64})\"")
                .matcher(read(ROOT.resolve("scripts/external/fetch_mods.py")));
        assertEquals(12, files.results().count());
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
    void examplesResolveSuiteMembersAndWorldFixtures() throws IOException {
        Path examples = ROOT.resolve("packages/scenario/examples");
        Path fixtures = ROOT.resolve("packages/scenario/fixtures");
        try (var files = Files.walk(examples)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                var json = JsonParser.parseString(read(file)).getAsJsonObject();
                if (json.has("scenarios")) {
                    for (var entry : json.getAsJsonArray("scenarios")) {
                        Path member = ROOT.resolve(entry.getAsString()).normalize();
                        assertTrue(member.startsWith(examples), file.toString());
                        ScenarioParser.parse(member);
                    }
                } else {
                    String reference = ScenarioParser.parse(file).fixture();
                    if (reference == null) continue;
                    Path fixture = ROOT.resolve(reference).normalize();
                    assertTrue(fixture.startsWith(fixtures), file.toString());
                    WorldFixtureParser.parse(fixture);
                }
            }
        }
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
