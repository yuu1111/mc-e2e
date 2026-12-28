package dev.mce2e.runner;

import static org.junit.jupiter.api.Assertions.*;

import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.ShotOptions;
import dev.mce2e.protocol.snapshot.SnapshotDiff;
import dev.mce2e.scenario.ScenarioParser;
import dev.mce2e.scenario.ScenarioStep;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

public class SpecificationTest {
    private static final String SPEC = "docs/spec.md";

    public static void main(String[] args) throws IOException {
        Path root = Path.of("").toAbsolutePath();
        Path spec = root.resolve(SPEC);
        String before = read(spec);
        String after = generate(root, before);
        if (!before.equals(after)) Files.writeString(spec, after);
    }

    private static String read(Path file) throws IOException {
        return Files.readString(file).replace("\r\n", "\n");
    }

    private static String generate(Path root, String text) throws IOException {
        text = replace(text, "environment", environment(root));
        text = replace(text, "external-mods", externalMods(root));
        var recipe = new com.google.gson.JsonArray();
        for (var step : com.google.gson.JsonParser.parseString(read(root.resolve(
                "packages/scenario/examples/jei-mekanism-integrated.json"))).getAsJsonObject().getAsJsonArray("steps")) {
            var action = step.getAsJsonObject();
            if (action.has("key") && action.get("key").getAsString().equals("u")) break;
            if (action.has("background")) recipe.add(action);
        }
        if (recipe.size() != 2) throw new IOException("Expected recipe inputs and output");
        String json = new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(recipe);
        text = replace(text, "recipe", "```json\n" + json + "\n```");
        String example = read(root.resolve("packages/sim-host/src/test/java/dev/mce2e/sim/MachineExample.java"));
        String usage = example.lines().dropWhile(line -> !line.stripLeading().startsWith("var initial ="))
                .takeWhile(line -> !line.stripLeading().startsWith("long done ="))
                .filter(line -> !line.contains("System.nanoTime()"))
                .collect(Collectors.joining("\n")).stripIndent();
        if (!usage.contains("host.advance(")) throw new IOException("Missing machine example");
        text = replace(text, "sim", "```java\n" + usage + "\n```");
        String limit = extract(root, "packages/agent-client/src/main/java/dev/mce2e/client/DrawCommands.java",
                "int LIMIT = ([0-9]+);");
        text = replace(text, "draw-limit", "描画命令は `" + limit
                + "` 件まで。全件・単独読み取りの `drawTruncated` が上限超過を示す。");
        text = replace(text, "drive", Drive.usage().entrySet().stream()
                .map(e -> "- `" + e.getKey() + "` " + e.getValue()).collect(Collectors.joining("\n")));
        text = replace(text, "runner", "```text\n" + RunnerOptions.usage().replace("\r\n", "\n") + "\n```");
        text = replace(text, "drive-timeout", driveTimeouts(root));
        text = replace(text, "screenshot", screenshot(root));
        text = replace(text, "snapshots", snapshots(root));
        text = replace(text, "scenario", ScenarioSpec.render(root));
        text = replace(text, "operations", OperationSpec.render(root));
        text = replace(text, "bridge", BridgeSpec.render(root));
        return replace(text, "profile", "```text\n" + ProfileManager.optionsText(ProfileManager.defaultProfile())
                .replace("\r\n", "\n").stripTrailing() + "\n```\n\n比較の既定値は `channelThreshold = "
                + SnapshotDiff.DEFAULT_CHANNEL_THRESHOLD + "`、`maxDiffPixelRatio = "
                + SnapshotDiff.DEFAULT_MAX_DIFF_PIXEL_RATIO + "`。タグや文字の意味は比較しない。");
    }

    private static String externalMods(Path root) throws IOException {
        var files = Pattern.compile("\"([A-Za-z0-9]+)\",\\s*\"(?:client/)?([^\"/]+[.]jar)\",\\s*\"([0-9a-f]{64})\"")
                .matcher(read(root.resolve("scripts/fetch-mods.py")));
        var table = new StringBuilder("| Modrinth 配布物（バージョン固定） | SHA-256 |\n|---|---|");
        int count = 0;
        while (files.find()) {
            table.append("\n| [").append(files.group(2)).append("](https://api.modrinth.com/v2/version/")
                    .append(files.group(1)).append(") | `").append(files.group(3)).append("` |");
            count++;
        }
        if (count != 7) throw new IOException("Expected seven pinned external mods");
        return table.toString();
    }

    private static String snapshots(Path root) throws IOException {
        Path examples = root.resolve("packages/scenario/examples");
        var used = new java.util.TreeSet<Path>();
        try (var scenarios = Files.list(examples)) {
            for (Path file : scenarios.filter(p -> p.toString().endsWith(".json")).toList()) {
                var json = com.google.gson.JsonParser.parseString(read(file));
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
            if (!present.equals(used)) throw new IOException("Sample snapshots: used=" + used + ", present=" + present);
        }
        return "基準画像（" + used.size() + " 枚）: " + used.stream()
                .map(p -> "[" + examples.relativize(p).toString().replace('\\', '/') + "]("
                        + "../" + root.relativize(p).toString().replace('\\', '/') + ")")
                .collect(Collectors.joining("、"));
    }

    private static String driveTimeouts(Path root) throws IOException {
        String source = read(root.resolve("packages/runner-cli/src/main/java/dev/mce2e/runner/DriveActions.java"));
        var table = new StringBuilder("| drive 操作 | 既定の応答待ち（ms） |\n|---|---:|\n");
        var entries = Pattern.compile("(?:case ([^\n]+?)|default) -> ([0-9_]+);").matcher(source);
        while (entries.find()) {
            String verbs = entries.group(1);
            table.append("| ").append(verbs == null ? "その他の操作" : verbs.replace('"', '`'))
                    .append(" | ").append(entries.group(2).replace("_", "")).append(" |\n");
            if (verbs == null) {
                String limit = extract(root, "packages/runner-cli/src/main/java/dev/mce2e/runner/DriveActions.java",
                        "integer[(]body, \"timeoutMs\", ([0-9_, ]+)[)]");
                return table + "\n`--timeout-ms` の範囲は " + limit.replace("_", "").replace(", ", "～")
                        + " ms。起動・停止やセッション探索は対象外。操作により通信の猶予時間が加わる。";
            }
        }
        throw new IOException("Missing drive timeout defaults");
    }

    private static String screenshot(Path root) throws IOException {
        String client = "packages/agent-client/src/main/java/dev/mce2e/client/ClientBridge.java";
        return "`settleFrames` は撮影前に待つフレーム数（0～" + Protocol.MAX_SETTLE_FRAMES
                + "、既定 " + extract(root, client, "\"settleFrames\", ([0-9]+), 0, Protocol.MAX_SETTLE_FRAMES")
                + "）。`freezePanorama` が true ならタイトルの回転を止める（既定 "
                + extract(root, client, "\"freezePanorama\", (true|false)") + "）。"
                + "`stage` は `" + String.join("`、`", ShotOptions.STAGES) + "`（既定 `"
                + ShotOptions.DEFAULT_STAGE + "`）。";
    }

    private static String replace(String text, String key, String value) {
        String start = "<!-- generated:" + key + " -->";
        String end = "<!-- end:" + key + " -->";
        int a = text.indexOf(start);
        int b = text.indexOf(end);
        if (a < 0 || b <= a || a != text.lastIndexOf(start) || b != text.lastIndexOf(end) || value.isBlank()) {
            throw new IllegalStateException("Invalid specification section: " + key);
        }
        return text.substring(0, a + start.length()) + "\n\n" + value.strip() + "\n\n" + text.substring(b);
    }

    private static String environment(Path root) throws IOException {
        Properties properties = new Properties();
        try (var file = Files.newBufferedReader(root.resolve("gradle.properties"))) {
            properties.load(file);
        }
        String script = "scripts/prepare-production.py";
        assertEquals(properties.getProperty("fabric_loader"), extract(root, script, "(?m)^FABRIC_LOADER = \"([^\"]+)\"$"));
        var releases = Pattern.compile("(?s)(CURRENT|LEGACY) = Release[(](.*?)[)]").matcher(read(root.resolve(script)));
        var versions = new java.util.HashSet<String>();
        while (releases.find()) {
            var values = Pattern.compile("\"([^\"]+)\"").matcher(releases.group(2)).results().map(m -> m.group(1)).toList();
            if (releases.group(1).equals("CURRENT")) {
                assertEquals(properties.getProperty("minecraft_version"), values.get(0));
                assertEquals(properties.getProperty("neo_version"), values.get(2));
                assertEquals(properties.getProperty("fabric_api"), values.get(5));
            } else {
                String settings = read(root.resolve("settings.gradle"));
                assertTrue(settings.contains("node('" + values.get(0) + "', dev.mcmultiver.Loader.NEOFORGE, '" + values.get(2) + "'"));
                assertTrue(settings.contains("node('" + values.get(0) + "', dev.mcmultiver.Loader.FABRIC, '" + values.get(5) + "'"));
            }
            versions.add(releases.group(1));
        }
        assertEquals(java.util.Set.of("CURRENT", "LEGACY"), versions);
        return "Minecraft " + properties.getProperty("minecraft_version") + " / NeoForge "
                + properties.getProperty("neo_version") + " / Fabric Loader " + properties.getProperty("fabric_loader")
                + " / Fabric API " + properties.getProperty("fabric_api") + " / Java "
                + extract(root, "packages/runner-cli/build.gradle", "JavaLanguageVersion[.]of[(]([0-9]+)[)]")
                + " / Gradle " + extract(root, "gradle/wrapper/gradle-wrapper.properties", "gradle-([0-9.]+)-")
                + " / ModDevGradle " + extract(root, System.getProperty("mce2e.multiverBuild"), "net[.]neoforged:moddev-gradle:([0-9.]+)")
                + "。ランナーは `packages/runner-cli/build/libs/runner-cli-" + properties.getProperty("mod_version") + "-all.jar`。";
    }

    private static String extract(Path root, String path, String regex) throws IOException {
        var match = Pattern.compile(regex).matcher(read(root.resolve(path)));
        if (!match.find()) throw new IllegalStateException("Missing version: " + path);
        return match.group(1);
    }

    @Test
    void packagedSkillAndGeneratedSectionsMatchTheSpecification() throws IOException {
        Path root = Path.of(System.getProperty("mce2e.root"));
        String spec = read(root.resolve(SPEC));
        assertTrue(spec.endsWith("\n"));
        var output = new java.io.ByteArrayOutputStream();
        try (var stream = new java.io.PrintStream(output, true, java.nio.charset.StandardCharsets.UTF_8)) {
            assertEquals(0, Drive.run(new String[]{"skill"}, stream, System.err));
        }
        assertEquals(spec, output.toString(java.nio.charset.StandardCharsets.UTF_8));
        assertEquals(generate(root, spec), spec, "Run :packages:runner-cli:updateSpec and review docs/spec.md");
        var options = Pattern.compile("case \"(--[a-z-]+)\"").matcher(read(root.resolve(
                "packages/runner-cli/src/main/java/dev/mce2e/runner/RunnerOptions.java")));
        while (options.find()) assertTrue(RunnerOptions.usage().contains(options.group(1)), options.group(1));
    }

    @Test
    void localDocumentationLinksResolve() throws IOException {
        Path root = Path.of(System.getProperty("mce2e.root"));
        var links = Pattern.compile("\\]\\(([^)]+)\\)");
        for (Path file : new Path[]{root.resolve("README.md"), root.resolve(SPEC)}) {
            String text = read(file);
            var matches = links.matcher(text);
            while (matches.find()) {
                String href = matches.group(1);
                if (href.startsWith("https://")) continue;
                String[] parts = href.split("#", 2);
                Path target = parts[0].isEmpty() ? file : file.resolveSibling(parts[0]).normalize();
                assertTrue(target.startsWith(root) && Files.exists(target), href);
                if (parts.length == 2) assertTrue(read(target).contains("id=\"" + parts[1] + "\""), href);
            }
        }
    }
}
