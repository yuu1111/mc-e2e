package dev.mce2e.scenario.fixture;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.function.Function;
import java.util.regex.Pattern;

final class FixtureFields {
    static final Pattern SAFE_NAME = Pattern.compile("[A-Za-z0-9._-]+");

    private FixtureFields() {}

    static void requireSafeName(String value, String field, String context) {
        if (!SAFE_NAME.matcher(value).matches() || value.equals(".") || value.equals("..")) {
            throw new FixtureFormatException(context + ": '" + field + "' must match [A-Za-z0-9._-]+");
        }
    }

    static JsonArray optionalArray(JsonObject object, String name, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!element.isJsonArray()) {
            throw new FixtureFormatException(context + ": '" + name + "' must be an array");
        }
        return element.getAsJsonArray();
    }

    static JsonObject optionalObject(JsonObject object, String name, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!element.isJsonObject()) {
            throw new FixtureFormatException(context + ": '" + name + "' must be an object");
        }
        return element.getAsJsonObject();
    }

    static String requiredString(JsonObject object, String name, String context) {
        String value = optionalString(object, name, context);
        if (value == null || value.isBlank()) {
            throw new FixtureFormatException(context + ": missing required string '" + name + "'");
        }
        return value;
    }

    static String optionalString(JsonObject object, String name, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new FixtureFormatException(context + ": '" + name + "' must be a string");
        }
        return element.getAsString();
    }

    static boolean requiredBoolean(JsonObject object, String name, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            throw new FixtureFormatException(context + ": missing required boolean '" + name + "'");
        }
        return asBoolean(element, name, context);
    }

    static boolean optionalBoolean(JsonObject object, String name, boolean defaultValue, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return defaultValue;
        }
        return asBoolean(element, name, context);
    }

    private static boolean asBoolean(JsonElement element, String name, String context) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isBoolean()) {
            throw new FixtureFormatException(context + ": '" + name + "' must be a boolean");
        }
        return element.getAsBoolean();
    }

    static long requiredLong(JsonObject object, String name, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            throw new FixtureFormatException(context + ": missing required integer '" + name + "'");
        }
        return asLong(element, name, context);
    }

    static Long optionalLong(JsonObject object, String name, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        return asLong(element, name, context);
    }

    private static long asLong(JsonElement element, String name, String context) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new FixtureFormatException(context + ": '" + name + "' must be an integer");
        }
        try {
            return element.getAsBigDecimal().longValueExact();
        } catch (ArithmeticException | NumberFormatException e) {
            throw new FixtureFormatException(context + ": '" + name + "' must be an integer", e);
        }
    }

    static int requiredInt(JsonObject object, String name, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            throw new FixtureFormatException(context + ": missing required integer '" + name + "'");
        }
        return asInt(element, name, context);
    }

    static Integer optionalInt(JsonObject object, String name, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        return asInt(element, name, context);
    }

    private static int asInt(JsonElement element, String name, String context) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new FixtureFormatException(context + ": '" + name + "' must be an integer");
        }
        try {
            return element.getAsBigDecimal().intValueExact();
        } catch (ArithmeticException | NumberFormatException e) {
            throw new FixtureFormatException(context + ": '" + name + "' must be an integer", e);
        }
    }

    static double requiredDouble(JsonObject object, String name, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            throw new FixtureFormatException(context + ": missing required number '" + name + "'");
        }
        return asDouble(element, name, context);
    }

    static Double optionalDouble(JsonObject object, String name, String context) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        return asDouble(element, name, context);
    }

    static float requiredFloat(JsonObject object, String name, String context) {
        return (float) requiredDouble(object, name, context);
    }

    static float optionalFloat(JsonObject object, String name, float defaultValue, String context) {
        Double value = optionalDouble(object, name, context);
        return value == null ? defaultValue : value.floatValue();
    }

    private static double asDouble(JsonElement element, String name, String context) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new FixtureFormatException(context + ": '" + name + "' must be a number");
        }
        double value = element.getAsDouble();
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            throw new FixtureFormatException(context + ": '" + name + "' must be finite");
        }
        return value;
    }

    static <T> T enumValue(String value, String context, Function<String, T> parse) {
        try {
            return parse.apply(value);
        } catch (IllegalArgumentException e) {
            throw new FixtureFormatException(context + ": " + e.getMessage(), e);
        }
    }
}
