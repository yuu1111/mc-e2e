package dev.mce2e.scenario.parser;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

final class ScenarioFields {
    private ScenarioFields() {}

    static List<String> stringArray(JsonObject object, String name, String context) {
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

    static JsonObject optionalObject(JsonObject object, String name, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!element.isJsonObject()) {
            throw new ScenarioFormatException(context + ": '" + name + "' must be an object");
        }
        return element.getAsJsonObject();
    }

    static String requiredString(JsonObject object, String name, String context) {
        String value = requiredStringAllowEmpty(object, name, context);
        if (value.isBlank()) {
            throw new ScenarioFormatException(context + ": '" + name + "' must not be blank");
        }
        return value;
    }

    static String requiredStringAllowEmpty(JsonObject object, String name, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            throw new ScenarioFormatException(context + ": missing required string '" + name + "'");
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new ScenarioFormatException(context + ": '" + name + "' must be a string");
        }
        return element.getAsString();
    }

    static String optionalString(JsonObject object, String name, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new ScenarioFormatException(context + ": '" + name + "' must be a string");
        }
        return element.getAsString();
    }

    static int requiredInt(JsonObject object, String name, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            throw new ScenarioFormatException(context + ": missing required integer '" + name + "'");
        }
        return asInt(element, name, context);
    }

    static int optionalInt(JsonObject object, String name, int defaultValue, String context) {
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

    static long optionalLong(JsonObject object, String name, long defaultValue, String context) {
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

    static double optionalDouble(JsonObject object, String name, double defaultValue, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return defaultValue;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new ScenarioFormatException(context + ": '" + name + "' must be a number");
        }
        return element.getAsDouble();
    }

    static boolean requiredBoolean(JsonObject object, String name, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            throw new ScenarioFormatException(context + ": missing required boolean '" + name + "'");
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isBoolean()) {
            throw new ScenarioFormatException(context + ": '" + name + "' must be a boolean");
        }
        return element.getAsBoolean();
    }

    static boolean optionalBoolean(JsonObject object, String name, boolean defaultValue, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return defaultValue;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isBoolean()) {
            throw new ScenarioFormatException(context + ": '" + name + "' must be a boolean");
        }
        return element.getAsBoolean();
    }
}
