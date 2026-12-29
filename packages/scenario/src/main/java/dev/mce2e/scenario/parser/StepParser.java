package dev.mce2e.scenario.parser;

import static dev.mce2e.scenario.parser.ActionValidator.validateDisplay;
import static dev.mce2e.scenario.parser.ActionValidator.validateInfer;
import static dev.mce2e.scenario.parser.ActionValidator.validateKey;
import static dev.mce2e.scenario.parser.ActionValidator.validateRead;
import static dev.mce2e.scenario.parser.ScenarioFields.optionalBoolean;
import static dev.mce2e.scenario.parser.ScenarioFields.optionalDouble;
import static dev.mce2e.scenario.parser.ScenarioFields.optionalInt;
import static dev.mce2e.scenario.parser.ScenarioFields.optionalLong;
import static dev.mce2e.scenario.parser.ScenarioFields.optionalObject;
import static dev.mce2e.scenario.parser.ScenarioFields.optionalString;
import static dev.mce2e.scenario.parser.ScenarioFields.requiredBoolean;
import static dev.mce2e.scenario.parser.ScenarioFields.requiredInt;
import static dev.mce2e.scenario.parser.ScenarioFields.requiredString;
import static dev.mce2e.scenario.parser.ScenarioFields.requiredStringAllowEmpty;
import static dev.mce2e.scenario.parser.ScenarioFields.stringArray;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.snapshot.SnapshotDiff;
import dev.mce2e.scenario.step.ElementSelector;
import dev.mce2e.scenario.step.ScenarioStep;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

final class StepParser {
    private static final long DEFAULT_WAIT_TIMEOUT_MS = 30_000L;
    private static final long DEFAULT_ACTION_TIMEOUT_MS = 10_000L;
    private static final long DEFAULT_COMMAND_TIMEOUT_MS = 15_000L;
    private static final Pattern SAFE_NAME = Pattern.compile("[A-Za-z0-9._-]+");

    private StepParser() {}

    static ScenarioStep parseStep(JsonObject step, String context) {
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
}
