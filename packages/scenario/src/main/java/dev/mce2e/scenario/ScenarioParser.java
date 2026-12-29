package dev.mce2e.scenario;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.snapshot.SnapshotDiff;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

public final class ScenarioParser {
    private static final long DEFAULT_WAIT_TIMEOUT_MS = 30_000L;
    private static final long DEFAULT_ACTION_TIMEOUT_MS = 10_000L;
    private static final long DEFAULT_COMMAND_TIMEOUT_MS = 15_000L;
    private static final Pattern SAFE_NAME = Pattern.compile("[A-Za-z0-9._-]+");

    private ScenarioParser() {}

    public static Scenario parse(Path scenarioFile) throws IOException {
        String text = Files.readString(scenarioFile, StandardCharsets.UTF_8);
        return parse(text, defaultName(scenarioFile));
    }

    public static Scenario parse(String json, String defaultName) {
        JsonElement rootElement;
        try {
            rootElement = ObservationJson.parse(json);
        } catch (JsonParseException e) {
            throw new ScenarioFormatException("Invalid scenario JSON: " + e.getMessage(), e);
        }
        if (!rootElement.isJsonObject()) {
            throw new ScenarioFormatException("Scenario root must be a JSON object");
        }
        JsonObject root = rootElement.getAsJsonObject();
        String name = optionalString(root, "name", "scenario");
        if (name == null || name.isBlank()) {
            name = defaultName;
        }
        String description = optionalString(root, "description", "scenario");
        String fixture = optionalString(root, "fixture", "scenario");
        if (fixture != null && fixture.isBlank()) {
            throw new ScenarioFormatException("scenario: 'fixture' must not be blank");
        }
        String server = optionalString(root, "server", "scenario");
        Scenario.ServerMode serverMode;
        try {
            serverMode = server == null ? Scenario.ServerMode.INTEGRATED : Scenario.ServerMode.parse(server);
        } catch (IllegalArgumentException e) {
            throw new ScenarioFormatException("scenario: " + e.getMessage(), e);
        }
        JsonElement stepsElement = root.get("steps");
        if (stepsElement == null || !stepsElement.isJsonArray()) {
            throw new ScenarioFormatException("'steps' must be a non-empty array");
        }
        JsonArray stepsArray = stepsElement.getAsJsonArray();
        if (stepsArray.isEmpty()) {
            throw new ScenarioFormatException("'steps' must be a non-empty array");
        }
        List<ScenarioStep> steps = new ArrayList<>(stepsArray.size());
        int recorded = -1;
        for (int i = 0; i < stepsArray.size(); i++) {
            JsonElement stepElement = stepsArray.get(i);
            String context = "steps[" + i + "]";
            if (!stepElement.isJsonObject()) {
                throw new ScenarioFormatException(context + " must be a JSON object");
            }
            JsonObject input = stepElement.getAsJsonObject();
            ScenarioStep parsed = parseStep(input, context);
            if (parsed.action().equals("record")) {
                String mode = requiredString(input, "mode", context);
                if (mode.equals("start") && recorded < 0) {
                    int fps = optionalInt(input, "fps", 10, context);
                    if (!requiredString(input, "name", context).matches("[a-zA-Z0-9_-]{1,64}") || fps < 1 || fps > 60) {
                        throw new ScenarioFormatException(context + ": invalid recording name or fps");
                    }
                    recorded = 0;
                } else if ((mode.equals("frames") || mode.equals("ticks")) && recorded >= 0) {
                    if (mode.equals("ticks")) {
                        int settle = optionalInt(input, "settleFrames", 2, context);
                        if (settle < 0 || settle > 120) {
                            throw new ScenarioFormatException(context + ": invalid settleFrames");
                        }
                        requiredString(input, "id", context);
                        requiredString(input, "field", context);
                        for (String axis : List.of("x", "y", "z")) {
                            requiredInt(input, axis, context);
                        }
                    }
                    int frames = requiredInt(input, "frames", context);
                    if (frames < 1 || frames > 120 || recorded + frames > 600) {
                        throw new ScenarioFormatException(context + ": invalid recording frame count");
                    }
                    recorded += frames;
                } else if (mode.equals("stop") && recorded > 0) {
                    recorded = -1;
                } else {
                    throw new ScenarioFormatException(context + ": expected record start, frames, stop in order");
                }
            }
            steps.add(parsed);
        }
        if (recorded >= 0) {
            throw new ScenarioFormatException("Missing record stop");
        }
        return new Scenario(name, description, fixture, steps, serverMode);
    }

    public static Path snapshotDirectory(Path scenarioFile) {
        Path absolute = scenarioFile.toAbsolutePath().normalize();
        String baseName = baseName(absolute.getFileName().toString());
        return absolute.getParent().resolve(baseName + "-snapshots");
    }

    private static ScenarioStep parseStep(JsonObject step, String context) {
        String action = requiredString(step, "action", context);
        return switch (action) {
            case "waitForScreen" -> new ScenarioStep.WaitForScreen(
                    requiredString(step, "screen", context),
                    timeout(step, DEFAULT_WAIT_TIMEOUT_MS, context));
            case "waitForState" -> {
                JsonObject client = optionalObject(step, "client", context);
                JsonObject server = optionalObject(step, "server", context);
                requireStateTarget(client, server, context);
                yield new ScenarioStep.WaitForState(client, server, timeout(step, DEFAULT_WAIT_TIMEOUT_MS, context));
            }
            case "waitForElement" -> new ScenarioStep.WaitForElement(
                    selector(step, context),
                    timeout(step, DEFAULT_WAIT_TIMEOUT_MS, context));
            case "click" -> new ScenarioStep.Click(
                    selector(step, context),
                    timeout(step, DEFAULT_ACTION_TIMEOUT_MS, context));
            case "type" -> new ScenarioStep.TypeText(
                    selector(step, context),
                    requiredStringAllowEmpty(step, "text", context),
                    timeout(step, DEFAULT_ACTION_TIMEOUT_MS, context));
            case "key" -> {
                String key = validateKey(step, context);
                if (key.equals("type")) {
                    yield operation(step, action, context);
                }
                List<String> modifiers = stringArray(step, "modifiers", context);
                boolean repeat = optionalBoolean(step, "repeat", false, context);
                if (step.has("mode") || step.has("ticks") || step.has("expect")) {
                    yield operation(step, action, context);
                }
                yield new ScenarioStep.Key(key, modifiers, repeat, timeout(step, DEFAULT_ACTION_TIMEOUT_MS, context));
            }
            case "waitForInferred", "assertInferred", "clickInferred", "hover", "assertServer" ->
                    operation(step, action, context);
            case "inspect" -> {
                for (String axis : List.of("x", "y", "z")) {
                    requiredInt(step, axis, context);
                }
                yield operation(step, action, context);
            }
            case "operate" -> {
                requiredString(step, "id", context);
                switch (requiredString(step, "op", context)) {
                    case "set", "scroll" -> requiredInt(step, "amount", context);
                    case "drag" -> requiredString(step, "target", context);
                    case "click" -> {}
                    default -> throw new ScenarioFormatException(context + ": unknown semantic operation");
                }
                yield operation(step, action, context);
            }
            case "record" -> operation(step, action, context);
            case "waitForSemantic", "assertSemantic", "clickSemantic" -> {
                requiredString(step, "id", context);
                yield operation(step, action, context);
            }
            case "goto" -> {
                for (String axis : List.of("x", "y", "z")) {
                    requiredInt(step, axis, context);
                }
                yield operation(step, action, context);
            }
            case "markEvents", "waitForEvent", "assertEvent" -> {
                String side = optionalString(step, "side", context);
                if (side != null && !List.of("client", "server").contains(side)) {
                    throw new ScenarioFormatException(context + ": invalid event side");
                }
                if (!action.equals("markEvents")) {
                    requiredString(step, "type", context);
                }
                if (step.has("after") && optionalLong(step, "after", -1, context) < 0) {
                    throw new ScenarioFormatException(context + ": negative after");
                }
                yield operation(step, action, context);
            }
            case "look", "move", "interact", "place", "dig", "attack", "give", "teleport", "observe",
                    "mouse", "resize", "frame", "waitFrames", "logs", "bench" -> operation(step, action, context);
            case "command" -> new ScenarioStep.Command(
                    requiredString(step, "command", context),
                    timeout(step, DEFAULT_COMMAND_TIMEOUT_MS, context),
                    optionalBoolean(step, "allowFailure", false, context));
            case "assertState" -> {
                JsonObject client = optionalObject(step, "client", context);
                JsonObject server = optionalObject(step, "server", context);
                requireStateTarget(client, server, context);
                yield new ScenarioStep.AssertState(client, server);
            }
            case "expectScreenshot" -> parseExpectScreenshot(step, context);
            default -> throw new ScenarioFormatException(context + ": unknown action '" + action + "'");
        };
    }

    private static ScenarioStep.Operation operation(JsonObject step, String action, String context) {
        long timeout = timeout(step, switch (action) {
            case "waitForInferred", "assertServer" -> DEFAULT_WAIT_TIMEOUT_MS;
            case "goto" -> 15000;
            case "key", "mouse", "move", "dig" -> 30000;
            case "record" -> 60000;
            default -> DEFAULT_ACTION_TIMEOUT_MS;
        }, context);
        if (timeout > 120_000) {
            throw new ScenarioFormatException(context + ": timeoutMs exceeds 120000");
        }
        if (action.equals("waitFrames") || action.equals("bench")) {
            int frames = requiredInt(step, "frames", context);
            if (frames < 1 || frames > 10_000) {
                throw new ScenarioFormatException(context + ": frames must be 1..10000");
            }
        }
        JsonObject request = step.deepCopy();
        request.remove("expect");
        if (action.equals("frame") || action.equals("resize")) {
            request.remove("action");
            request.remove("timeoutMs");
            validateDisplay(action, request, context);
        } else if (action.endsWith("Inferred") || action.equals("hover") || action.equals("assertServer")) {
            request.remove("action");
            request.remove("timeoutMs");
            if (action.equals("assertServer")) {
                validateRead(request, context);
            } else {
                if (request.has("op")) {
                    throw new ScenarioFormatException(context + ": op is determined by action");
                }
                if (action.equals("clickInferred")) {
                    request.addProperty("op", "click");
                }
                if (action.equals("hover")) {
                    request.addProperty("op", "hover");
                }
                validateInfer(request, context);
            }
        } else {
            request.addProperty("timeoutMs", timeout);
        }
        JsonObject expected = optionalObject(step, "expect", context);
        if (expected == null) {
            expected = new JsonObject();
        }
        if (!action.endsWith("Event") && !action.endsWith("Semantic") && !expected.has("success")) {
            expected.addProperty("success", true);
        }
        return new ScenarioStep.Operation(action, request, expected, timeout);
    }

    public static String validateKey(JsonObject body, String context) {
        String key = requiredString(body, "key", context);
        if (key.equals("type")) {
            only(body, context, "action", "key", "text", "mode", "timeoutMs", "expect");
            if (body.has("mode") && !requiredString(body, "mode", context).equals("press")) {
                throw new ScenarioFormatException(context + ": key type requires mode press");
            }
            if (requiredStringAllowEmpty(body, "text", context).isEmpty()) {
                throw new ScenarioFormatException(context + ": key type requires non-empty text");
            }
        } else if (body.has("text")) {
            throw new ScenarioFormatException(context + ": text requires key type");
        }
        return key;
    }

    public static void validateInfer(JsonObject body, String context) {
        only(body, context, "op", "kind", "sprite", "item", "narration", "type", "inventory", "accepts", "material", "fluid", "background", "cell", "count", "page", "index", "center", "all", "slot", "labelKey", "text", "id", "path", "x", "y");
        String op = body.has("op") ? requiredString(body, "op", context) : "read";
        if (!List.of("read", "click", "hover").contains(op)) {
            throw new ScenarioFormatException(context + ": unknown infer operation");
        }
        boolean all = optionalBoolean(body, "all", false, context);
        boolean center = optionalBoolean(body, "center", false, context);
        if (all && (!op.equals("read") || body.has("index"))) {
            throw new ScenarioFormatException(context + ": all requires read without index");
        }
        if (center && (op.equals("read") || !body.has("kind"))) {
            throw new ScenarioFormatException(context + ": center requires click or hover with kind");
        }
        if (!op.equals("read") && body.keySet().stream().allMatch(Set.of("op", "center", "index", "all")::contains)) {
            throw new ScenarioFormatException(context + ": " + op + " requires a selector");
        }
        for (String key : List.of("kind", "sprite", "item", "narration", "type", "inventory", "accepts", "material", "fluid", "background", "labelKey", "text", "id", "path")) {
            if (body.has(key)) {
                requiredString(body, key, context);
            }
        }
        if (body.has("inventory") && !List.of("menu", "player").contains(body.get("inventory").getAsString())) {
            throw new ScenarioFormatException(context + ": invalid inventory");
        }
        for (String key : List.of("slot", "count", "index", "page", "cell")) {
            if (body.has(key) && requiredInt(body, key, context) < (key.equals("page") ? 1 : 0)) {
                throw new ScenarioFormatException(context + ": invalid " + key);
            }
        }
        if (body.has("x") || body.has("y")) {
            if (!op.equals("read") && body.has("index") && Set.of("op", "x", "y", "center", "all", "index").containsAll(body.keySet())) {
                throw new ScenarioFormatException(context + ": index cannot select a coordinate");
            }
            requiredInt(body, "x", context);
            requiredInt(body, "y", context);
        }
    }

    public static void validateDisplay(String action, JsonObject body, String context) {
        if (action.equals("resize")) {
            only(body, context, "width", "height", "guiScale");
            for (String key : List.of("width", "height", "guiScale")) {
                if (requiredInt(body, key, context) < 1) {
                    throw new ScenarioFormatException(context + ": invalid " + key);
                }
            }
        } else {
            String op = requiredString(body, "op", context);
            if (op.equals("pause")) {
                only(body, context, "op", "autoResumeMs");
                if (body.has("autoResumeMs")) {
                    int ms = requiredInt(body, "autoResumeMs", context);
                    if (ms < 1 || ms > 120000) {
                        throw new ScenarioFormatException(context + ": autoResumeMs must be 1..120000");
                    }
                }
            } else {
                only(body, context, "op");
                if (!List.of("step", "resume", "status").contains(op)) {
                    throw new ScenarioFormatException(context + ": unknown frame operation");
                }
            }
        }
    }

    public static void validateRead(JsonObject body, String context) {
        if (body.has("fields") && !body.get("fields").isJsonArray()) {
            throw new ScenarioFormatException(context + ": fields must be an array");
        }
        readLimit(body, context, "maxBytes", 256, 67_108_864);
        readLimit(body, context, "maxDepth", 1, 256);
        readLimit(body, context, "maxNodes", 1, 1_000_000);
        if (body.has("player")) {
            requiredString(body, "player", context);
        }
        if (body.has("dimension")) {
            requiredString(body, "dimension", context);
        }
        switch (requiredString(body, "target", context)) {
            case "gametest" -> only(body, context, "target", "maxBytes", "maxDepth", "maxNodes");
            case "recipe" -> {
                only(body, context, "target", "recipe", "item", "input", "maxBytes", "maxDepth", "maxNodes");
                if (body.has("input") && (!body.has("recipe") || !body.get("input").isJsonObject())) {
                    throw new ScenarioFormatException(context + ": input requires a recipe ID and a JSON object");
                }
                if (body.has("recipe") == body.has("item")) {
                    throw new ScenarioFormatException(context + ": specify exactly one of recipe and item");
                }
                requiredString(body, body.has("recipe") ? "recipe" : "item", context);
            }
            case "player" -> only(body, context, "target", "fields", "maxBytes", "maxDepth", "maxNodes", "player");
            case "world" -> only(body, context, "target", "fields", "maxBytes", "maxDepth", "maxNodes", "player", "dimension");
            case "blockEntity" -> {
                only(body, context, "target", "fields", "maxBytes", "maxDepth", "maxNodes", "player", "dimension", "x", "y", "z");
                for (String axis : List.of("x", "y", "z")) {
                    requiredInt(body, axis, context);
                }
            }
            case "entity" -> {
                only(body, context, "target", "fields", "maxBytes", "maxDepth", "maxNodes", "player", "dimension", "entity", "entityId");
                if (body.has("entity") == body.has("entityId")) {
                    throw new ScenarioFormatException(context + ": specify exactly one of entity and entityId");
                }
                if (body.has("entity")) {
                    requiredString(body, "entity", context);
                } else {
                    requiredInt(body, "entityId", context);
                }
            }
            default -> throw new ScenarioFormatException(context + ": unknown server read target");
        }
    }

    private static void readLimit(JsonObject body, String context, String key, int min, int max) {
        if (!body.has(key)) {
            return;
        }
        int value = requiredInt(body, key, context);
        if (value < min || value > max) {
            throw new ScenarioFormatException(context + ": " + key + " must be " + min + ".." + max);
        }
    }

    private static void only(JsonObject body, String context, String... keys) {
        List<String> allowed = List.of(keys);
        for (String key : body.keySet()) {
            if (!allowed.contains(key)) {
                throw new ScenarioFormatException(context + ": unexpected argument " + key);
            }
        }
    }

    private static SnapshotDiff.Rect rectangle(JsonElement value, String context) {
        if (!value.isJsonObject()) {
            throw new ScenarioFormatException(context + " must be a rectangle");
        }
        JsonObject rect = value.getAsJsonObject();
        return new SnapshotDiff.Rect(requiredInt(rect, "x", context), requiredInt(rect, "y", context),
                requiredInt(rect, "width", context), requiredInt(rect, "height", context));
    }

    private static ScenarioStep.ExpectScreenshot parseExpectScreenshot(JsonObject step, String context) {
        String name = requiredString(step, "name", context);
        if (!SAFE_NAME.matcher(name).matches() || name.equals(".") || name.equals("..")) {
            throw new ScenarioFormatException(context + ": 'name' must match [A-Za-z0-9._-]+");
        }
        int settleFrames = requiredInt(step, "settleFrames", context);
        if (settleFrames < 0 || settleFrames > Protocol.MAX_SETTLE_FRAMES) {
            throw new ScenarioFormatException(context + ": 'settleFrames' must be between 0 and " + Protocol.MAX_SETTLE_FRAMES);
        }
        boolean freezePanorama = requiredBoolean(step, "freezePanorama", context);
        int channelThreshold = optionalInt(step, "channelThreshold", SnapshotDiff.DEFAULT_CHANNEL_THRESHOLD, context);
        double maxDiffPixelRatio = optionalDouble(step, "maxDiffPixelRatio", SnapshotDiff.DEFAULT_MAX_DIFF_PIXEL_RATIO, context);
        try {
            SnapshotDiff.Rect region = step.has("region") ? rectangle(step.get("region"), context + ".region") : null;
            List<SnapshotDiff.Rect> masks = new ArrayList<>();
            if (step.has("masks")) {
                if (!step.get("masks").isJsonArray()) {
                    throw new ScenarioFormatException(context + ".masks must be an array");
                }
                for (JsonElement value : step.getAsJsonArray("masks")) {
                    masks.add(rectangle(value, context + ".masks[" + masks.size() + "]"));
                }
            }
            SnapshotDiff.Options options = new SnapshotDiff.Options(channelThreshold, maxDiffPixelRatio, region, masks);
            return new ScenarioStep.ExpectScreenshot(name, settleFrames, freezePanorama, channelThreshold,
                    maxDiffPixelRatio, options.region(), options.masks());
        } catch (IllegalArgumentException e) {
            throw new ScenarioFormatException(context + ": " + e.getMessage(), e);
        }
    }

    private static ElementSelector selector(JsonObject step, String context) {
        String path = optionalString(step, "path", context);
        String label = optionalString(step, "label", context);
        String labelKey = optionalString(step, "labelKey", context);
        try {
            return new ElementSelector(path, label, labelKey);
        } catch (IllegalArgumentException e) {
            throw new ScenarioFormatException(context + ": " + e.getMessage(), e);
        }
    }

    private static void requireStateTarget(JsonObject client, JsonObject server, String context) {
        if (client == null && server == null) {
            throw new ScenarioFormatException(context + ": at least one of 'client' or 'server' is required");
        }
    }

    private static long timeout(JsonObject step, long defaultValue, String context) {
        long value = optionalLong(step, "timeoutMs", defaultValue, context);
        if (value <= 0) {
            throw new ScenarioFormatException(context + ": 'timeoutMs' must be greater than 0");
        }
        return value;
    }

    private static List<String> stringArray(JsonObject object, String name, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return List.of();
        }
        if (!element.isJsonArray()) {
            throw new ScenarioFormatException(context + ": '" + name + "' must be an array of strings");
        }
        List<String> values = new ArrayList<>();
        for (JsonElement item : element.getAsJsonArray()) {
            if (!item.isJsonPrimitive() || !item.getAsJsonPrimitive().isString() || item.getAsString().isBlank()) {
                throw new ScenarioFormatException(context + ": '" + name + "' must contain non-empty strings");
            }
            values.add(item.getAsString());
        }
        return List.copyOf(values);
    }

    private static JsonObject optionalObject(JsonObject object, String name, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!element.isJsonObject()) {
            throw new ScenarioFormatException(context + ": '" + name + "' must be an object");
        }
        return element.getAsJsonObject();
    }

    private static String requiredString(JsonObject object, String name, String context) {
        String value = requiredStringAllowEmpty(object, name, context);
        if (value.isBlank()) {
            throw new ScenarioFormatException(context + ": '" + name + "' must not be blank");
        }
        return value;
    }

    private static String requiredStringAllowEmpty(JsonObject object, String name, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            throw new ScenarioFormatException(context + ": missing required string '" + name + "'");
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new ScenarioFormatException(context + ": '" + name + "' must be a string");
        }
        return element.getAsString();
    }

    private static String optionalString(JsonObject object, String name, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new ScenarioFormatException(context + ": '" + name + "' must be a string");
        }
        return element.getAsString();
    }

    private static int requiredInt(JsonObject object, String name, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            throw new ScenarioFormatException(context + ": missing required integer '" + name + "'");
        }
        return asInt(element, name, context);
    }

    private static int optionalInt(JsonObject object, String name, int defaultValue, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return defaultValue;
        }
        return asInt(element, name, context);
    }

    private static int asInt(JsonElement element, String name, String context) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new ScenarioFormatException(context + ": '" + name + "' must be an integer");
        }
        try {
            double value = element.getAsDouble();
            if (Double.isNaN(value) || Double.isInfinite(value) || value != Math.rint(value)) {
                throw new ScenarioFormatException(context + ": '" + name + "' must be an integer");
            }
            if (value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) {
                throw new ScenarioFormatException(context + ": " + name + " outside integer range");
            }
            return (int) value;
        } catch (NumberFormatException e) {
            throw new ScenarioFormatException(context + ": '" + name + "' must be an integer");
        }
    }

    private static long optionalLong(JsonObject object, String name, long defaultValue, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return defaultValue;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new ScenarioFormatException(context + ": '" + name + "' must be an integer");
        }
        try {
            return element.getAsBigDecimal().longValueExact();
        } catch (NumberFormatException | ArithmeticException e) {
            throw new ScenarioFormatException(context + ": '" + name + "' must be an integer");
        }
    }

    private static double optionalDouble(JsonObject object, String name, double defaultValue, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return defaultValue;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new ScenarioFormatException(context + ": '" + name + "' must be a number");
        }
        return element.getAsDouble();
    }

    private static boolean requiredBoolean(JsonObject object, String name, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            throw new ScenarioFormatException(context + ": missing required boolean '" + name + "'");
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isBoolean()) {
            throw new ScenarioFormatException(context + ": '" + name + "' must be a boolean");
        }
        return element.getAsBoolean();
    }

    private static boolean optionalBoolean(JsonObject object, String name, boolean defaultValue, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return defaultValue;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isBoolean()) {
            throw new ScenarioFormatException(context + ": '" + name + "' must be a boolean");
        }
        return element.getAsBoolean();
    }

    private static String defaultName(Path scenarioFile) {
        return baseName(scenarioFile.getFileName().toString());
    }

    private static String baseName(String fileName) {
        int dot = fileName.lastIndexOf('.');
        String base = dot > 0 ? fileName.substring(0, dot) : fileName;
        return base.isBlank() ? "scenario" : base;
    }
}
