package dev.mce2e.v26_4_1.server.request;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.http.BridgeException;

public final class RequestFields {
    private RequestFields() {}

    public static JsonArray optionalArray(JsonObject object, String name) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!element.isJsonArray()) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Field '" + name + "' must be an array");
        }
        return element.getAsJsonArray();
    }

    public static JsonObject optionalObject(JsonObject object, String name) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!element.isJsonObject()) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Field '" + name + "' must be an object");
        }
        return element.getAsJsonObject();
    }

    public static String optionalString(JsonObject object, String name) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Field '" + name + "' must be a string");
        }
        return element.getAsString();
    }

    public static Boolean optionalBoolean(JsonObject object, String name) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isBoolean()) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Field '" + name + "' must be a boolean");
        }
        return element.getAsBoolean();
    }

    public static Long optionalLong(JsonObject object, String name) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Field '" + name + "' must be an integer");
        }
        try {
            return element.getAsBigDecimal().longValueExact();
        } catch (ArithmeticException | NumberFormatException e) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Field '" + name + "' must be an integer");
        }
    }

    public static Integer optionalInt(JsonObject object, String name) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Field '" + name + "' must be an integer");
        }
        try {
            return element.getAsBigDecimal().intValueExact();
        } catch (ArithmeticException | NumberFormatException e) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Field '" + name + "' must be an integer");
        }
    }

    public static int requiredInt(JsonObject object, String name) {
        Integer value = optionalInt(object, name);
        if (value == null) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Missing required integer field '" + name + "'");
        }
        return value;
    }

    public static Double optionalDouble(JsonObject object, String name) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Field '" + name + "' must be a number");
        }
        return element.getAsDouble();
    }

    public static double requiredDouble(JsonObject object, String name) {
        Double value = optionalDouble(object, name);
        if (value == null) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Missing required number field '" + name + "'");
        }
        return value;
    }

    public static float optionalFloat(JsonObject object, String name, float defaultValue) {
        Double value = optionalDouble(object, name);
        return value == null ? defaultValue : value.floatValue();
    }

    public static String scalarString(JsonElement element, String context) {
        if (element == null || element.isJsonNull() || !element.isJsonPrimitive()) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, context + " must be a string, number, or boolean");
        }
        return element.getAsString();
    }

    public static String requiredString(JsonObject request, String name) {
        String value = optionalString(request, name);
        if (value == null) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Missing required string field '" + name + "'");
        }
        return value;
    }
}
