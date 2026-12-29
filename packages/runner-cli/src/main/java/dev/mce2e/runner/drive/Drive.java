package dev.mce2e.runner.drive;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mce2e.runner.report.ReportSanitizer;
import dev.mce2e.runner.runtime.BridgeClient;
import dev.mce2e.runner.runtime.RunnerOptions.Loader;
import dev.mce2e.runner.runtime.RunnerOptions;
import java.io.IOException;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class Drive {
    private static final Gson JSON = new GsonBuilder().disableHtmlEscaping().serializeNulls().create();
    private static final Gson HUMAN = JSON.newBuilder().setPrettyPrinting().create();
    private static final Set<String> FLAGS = Set.of("json", "headless", "repeat", "freezePanorama", "tail", "raw", "force", "gradleLaunch", "testMod", "center", "all");
    private static final Set<String> NUMBERS = Set.of("x", "y", "z", "yaw", "pitch", "distance", "count", "page", "index", "cell",
            "slot", "ticks", "frames", "entityId", "timeoutMs", "limit", "settleFrames", "after", "fps", "amount",
            "maxBytes", "maxDepth", "maxNodes", "width", "height", "guiScale", "autoResumeMs");

    private Drive() {}

    public static Map<String, String> usage() {
        Map<String, String> verbs = new LinkedHashMap<>();
        verbs.put("skill", "操作一覧を表示 (help, --help も可)");
        verbs.put("start", "[--loader neoforge|forge|fabric] [--headless] [--test-mod] [--server integrated|dedicated] [--fixture FILE] [--config-from ID] [--run-id ID] [--gradle-launch | [--production-client FILE] [--production-server FILE]]");
        verbs.put("list", "接続可能なプロファイルを列挙");
        verbs.putAll(DriveActions.usage());
        verbs.put("stop", "正常終了を要求する。停止できないときだけ `drive stop --force --run-id ID --side client` または `--side server`。対象 1 JVM のみ。Gradle は対象外。未保存の変更は失われる。");
        verbs.put("quit", "stop と同じ。専用ではサーバーも停止");
        return verbs;
    }

    public static int run(String[] argv, PrintStream out, PrintStream err) {
        boolean machine = Arrays.asList(argv).contains("--json");
        Path cwd = Path.of("").toAbsolutePath();
        try {
            String verb = argv.length == 0 ? "skill" : argv[0];
            if (Set.of("help", "--help", "-h").contains(verb)) {
                verb = "skill";
            }
            if (!usage().containsKey(verb)) {
                throw new IllegalArgumentException("Unknown drive verb: " + verb);
            }
            JsonObject args = parse(verb, argv);
            args.remove("json");
            Path root = cwd.resolve(take(args, "repoRoot", ".")).normalize();
            JsonObject data = dispatch(root, verb, args);
            boolean ok = !data.has("success") || data.get("success").getAsBoolean();
            if (!ok) {
                String message = data.has("reason") ? data.get("reason").getAsString() : "Action rejected";
                return fail(out, err, machine, 1, "REJECTED", message, data);
            }
            if (machine) {
                out.println(JSON.toJson(Map.of("ok", true, "data", data)));
            } else if (verb.equals("skill")) {
                out.print(data.get("skill").getAsString());
            } else {
                printHuman(out, verb, data);
            }
            return 0;
        } catch (IllegalArgumentException e) {
            return fail(out, err, machine, 2, "USAGE", e.getMessage(), null);
        } catch (java.nio.file.FileAlreadyExistsException e) {
            return fail(out, err, machine, 1, "ALREADY_EXISTS", "Refusing to overwrite: " + e.getFile(), null);
        } catch (java.nio.file.NoSuchFileException e) {
            return fail(out, err, machine, 1, "NOT_FOUND", "File not found: " + e.getFile(), null);
        } catch (IOException | RuntimeException e) {
            String code = e instanceof BridgeClient.BridgeCallException call ? call.code() : "DRIVE_ERROR";
            return fail(out, err, machine, 1, code, e.getMessage(), null);
        }
    }

    private static void printHuman(PrintStream out, String verb, JsonObject data) {
        out.println(verb + " OK");
        if (verb.equals("screen") && data.has("root")) {
            printNode(out, data.getAsJsonObject("root"), "");
        } else if (verb.equals("logs") && data.has("entries")) {
            for (JsonElement item : data.getAsJsonArray("entries")) {
                JsonObject entry = item.getAsJsonObject();
                out.printf("%s [%s] %s: %s%n", field(entry, "time"), field(entry, "level"),
                        field(entry, "logger"), field(entry, "message"));
            }
            out.println("count: " + data.get("count"));
        } else {
            data.entrySet().forEach(e -> out.println(e.getKey() + ": " + (e.getValue().isJsonPrimitive()
                    ? e.getValue().getAsString() : HUMAN.toJson(e.getValue()))));
        }
    }

    private static String field(JsonObject item, String name) {
        return item.has(name) && !item.get(name).isJsonNull() ? item.get(name).getAsString() : "";
    }

    private static void printNode(PrintStream out, JsonObject node, String indent) {
        if (node.has("semantic") && !node.get("semantic").isJsonNull()) {
            out.println(indent + "semantic " + node.get("semantic"));
        }
        out.printf("%s%s  %s  %s  %s%s%s%n", indent, field(node, "path"), field(node, "type"),
                field(node, "label"), field(node, "labelKey"),
                "false".equals(field(node, "enabled")) ? " [disabled]" : "",
                "false".equals(field(node, "visible")) ? " [hidden]" : "");
        if (node.has("children")) {
            for (JsonElement child : node.getAsJsonArray("children")) {
                printNode(out, child.getAsJsonObject(), indent + "  ");
            }
        }
    }

    private static int fail(PrintStream out, PrintStream err, boolean machine, int exit, String code,
                            String message, JsonObject data) {
        String reason = message == null || message.isBlank() ? code : message.lines().findFirst().orElse(code);
        reason = ReportSanitizer.sanitize(reason, Path.of(""));
        if (!machine) {
            err.println(code + ": " + reason);
        } else {
            JsonObject result = new JsonObject();
            result.addProperty("ok", false);
            result.add("error", JSON.toJsonTree(Map.of("code", code, "message", reason)));
            if (data != null) {
                result.add("data", data);
            }
            out.println(JSON.toJson(result));
        }
        return exit;
    }

    private static JsonObject dispatch(Path root, String verb, JsonObject args) throws IOException {
        JsonObject data = new JsonObject();
        if (verb.equals("skill")) {
            requireEmpty(args);
            StringBuilder help = new StringBuilder("Usage: runner-cli drive <verb> [options] [--json]\n\n");
            usage().forEach((name, description) -> help.append("- `").append(name).append("` ")
                    .append(description).append('\n'));
            data.addProperty("skill", help.toString());
            return data;
        }
        if (verb.equals("list")) {
            requireEmpty(args);
            data.add("sessions", JSON.toJsonTree(DriveSession.find(root, null, null).stream()
                    .map(DriveSession::describe).toList()));
            return data;
        }
        String id = take(args, "runId", null);
        if (id != null) {
            RunnerOptions.requireSafeName(id, "--run-id");
            if (id.endsWith(".")) {
                throw new IllegalArgumentException("Invalid trailing dot in --run-id");
            }
        }
        if (verb.equals("start")) {
            String requested = take(args, "loader", null);
            Loader loader = requested == null ? Loader.defaultLoader() : Loader.parse(requested);
            if (!loader.isRepository(root)) {
                throw new IllegalArgumentException("Specify --repo-root pointing to mc-e2e");
            }
            if (id == null) {
                id = RunnerOptions.generateRunId();
            }
            String mode = take(args, "server", "integrated");
            if (!Set.of("integrated", "dedicated").contains(mode)) {
                throw new IllegalArgumentException("Expected --server integrated or dedicated");
            }
            String file = take(args, "fixture", null);
            boolean headless = args.remove("headless") != null;
            boolean gradle = args.remove("gradleLaunch") != null;
            boolean testMod = args.remove("testMod") != null;
            String production = take(args, "productionClient", null);
            String serverArgs = take(args, "productionServer", null);
            String previous = take(args, "configFrom", null);
            if (previous != null) {
                RunnerOptions.requireSafeName(previous, "--config-from");
            }
            requireEmpty(args);
            data = DriveLifecycle.start(root, id, mode.equals("dedicated"), headless,
                    file == null ? null : root.resolve(file), loader, gradle,
                    production == null ? null : root.resolve(production),
                    serverArgs == null ? null : root.resolve(serverArgs), testMod, previous);
            data.addProperty("runId", id);
            return data;
        }
        String profile = take(args, "profile", null);
        if (profile != null && id != null) {
            throw new IllegalArgumentException("Choose --profile or --run-id, not both");
        }
        if (verb.equals("stop") && args.remove("force") != null) {
            String side = take(args, "side", "");
            if (id == null || !(side.equals("client") || side.equals("server"))) {
                throw new IllegalArgumentException("Forced stop requires --run-id ID --side client|server");
            }
            requireEmpty(args);
            DriveOwnership.force(root.resolve("profile/drive").resolve(id).resolve(side), side);
            data.addProperty("forced", true);
            data.addProperty("side", side);
            return data;
        }
        List<DriveSession> sessions = DriveSession.find(root, id, profile);
        if (sessions.isEmpty()) {
            throw new IOException("No live bridge found. Check drive list, --profile or --run-id, or use drive start.");
        }
        if (sessions.size() > 1) {
            throw new IOException("Multiple sessions. Select --run-id or --profile: "
                    + sessions.stream().map(DriveSession::profile).toList());
        }
        return sessions.getFirst().execute(verb, args, root);
    }

    private static String take(JsonObject args, String key, String fallback) {
        if (!args.has(key)) {
            return fallback;
        }
        String value = args.remove(key).getAsString();
        if (value.isBlank()) {
            throw new IllegalArgumentException("Empty option: " + key);
        }
        return value;
    }

    private static void requireEmpty(JsonObject args) {
        if (!args.isEmpty()) {
            throw new IllegalArgumentException("Unexpected options: " + args.keySet());
        }
    }

    static JsonObject parse(String verb, String[] argv) {
        JsonObject args = new JsonObject();
        for (int i = 1; i < argv.length; i++) {
            String option = argv[i];
            if (!option.matches("--[a-z][a-z0-9]*(-[a-z0-9]+)*")) {
                throw new IllegalArgumentException("Expected --option");
            }
            String key = java.util.regex.Pattern.compile("-([a-z0-9])").matcher(option.substring(2))
                    .replaceAll(m -> m.group(1).toUpperCase(java.util.Locale.ROOT));
            if (args.has(key)) {
                throw new IllegalArgumentException("Repeated " + option);
            }
            if (FLAGS.contains(key)) {
                args.addProperty(key, true);
                continue;
            }
            if (++i == argv.length || argv[i].startsWith("--")) {
                throw new IllegalArgumentException("Missing value for " + option);
            }
            String value = argv[i];
            try {
                if (NUMBERS.contains(key)) {
                    BigDecimal number = new BigDecimal(value);
                    if (!Double.isFinite(number.doubleValue())) {
                        throw new NumberFormatException();
                    }
                    args.addProperty(key, number);
                } else if (verb.equals("shot") && key.equals("region")) {
                    String[] parts = value.split(",", -1);
                    if (parts.length != 4) {
                        throw new IllegalArgumentException();
                    }
                    JsonObject region = new JsonObject();
                    int index = 0;
                    for (String name : List.of("x", "y", "width", "height")) {
                        region.addProperty(name, Integer.parseInt(parts[index++]));
                    }
                    args.add(key, region);
                } else if (verb.equals("read") && key.equals("fields")) {
                    args.add(key, JSON.toJsonTree(value.split(",", -1)));
                } else if (key.equals("modifiers") || key.equals("points")
                        || (verb.equals("read") && key.equals("input"))
                        || (verb.equals("wait") && (key.equals("client") || key.equals("server")))) {
                    JsonElement json = JsonParser.parseString(value);
                    boolean array = key.equals("modifiers") || key.equals("points");
                    if (array ? !json.isJsonArray() : !json.isJsonObject()) {
                        throw new IllegalArgumentException();
                    }
                    args.add(key, json);
                } else {
                    args.addProperty(key, value);
                }
            } catch (RuntimeException e) {
                throw new IllegalArgumentException("Invalid value for " + option);
            }
        }
        return args;
    }
}
