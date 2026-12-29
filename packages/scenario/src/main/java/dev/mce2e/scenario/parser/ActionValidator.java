package dev.mce2e.scenario.parser;

import static dev.mce2e.scenario.parser.ScenarioFields.optionalBoolean;
import static dev.mce2e.scenario.parser.ScenarioFields.requiredInt;
import static dev.mce2e.scenario.parser.ScenarioFields.requiredString;
import static dev.mce2e.scenario.parser.ScenarioFields.requiredStringAllowEmpty;

import com.google.gson.JsonObject;
import java.util.List;
import java.util.Set;

public final class ActionValidator {
    private ActionValidator() {}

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
}
