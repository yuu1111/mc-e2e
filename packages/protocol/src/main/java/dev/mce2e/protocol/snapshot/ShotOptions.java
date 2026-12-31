package dev.mce2e.protocol.snapshot;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce2e.protocol.snapshot.SnapshotDiff.Rect;
import java.util.List;

public record ShotOptions(String stage, Rect region) {
    public static final List<String> STAGES = List.of("final", "world", "ui", "all");
    public static final List<String> LAYERS = List.of("world", "ui", "final");
    public static final String DEFAULT_STAGE = "final";

    public ShotOptions {
        if (!STAGES.contains(stage)) {
            throw new IllegalArgumentException("Expected stage: " + STAGES);
        }
    }

    public static ShotOptions parse(JsonObject request) {
        JsonElement value = request.get("stage");
        if (value != null && (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString())) {
            throw new IllegalArgumentException("stage must be a string");
        }
        String stage = value == null ? DEFAULT_STAGE : value.getAsString();
        if (!request.has("region")) {
            return new ShotOptions(stage, null);
        }
        if (!request.get("region").isJsonObject()
                || request.getAsJsonObject("region").entrySet().size() != 4
                || !List.of("x", "y", "width", "height").stream().allMatch(request.getAsJsonObject("region")::has)) {
            throw new IllegalArgumentException("region requires x, y, width, height");
        }
        JsonObject box = request.getAsJsonObject("region");
        return new ShotOptions(stage, new Rect(integer(box, "x"), integer(box, "y"),
                integer(box, "width"), integer(box, "height")));
    }

    private static int integer(JsonObject box, String key) {
        JsonElement value = box.get(key);
        if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) {
            try {
                return value.getAsBigDecimal().intValueExact();
            } catch (ArithmeticException | NumberFormatException e) {
                throw new IllegalArgumentException("Invalid region." + key, e);
            }
        }
        throw new IllegalArgumentException("Expected integer: region." + key);
    }
}
