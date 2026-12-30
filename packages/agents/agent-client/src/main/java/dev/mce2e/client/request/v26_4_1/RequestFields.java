package dev.mce2e.client.request.v26_4_1;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.http.BridgeException;

public final class RequestFields {
    private RequestFields() {}

    public static String requiredString(JsonObject request, String name) {
        String value = optionalString(request, name);
        if (value == null) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Missing required string field '" + name + "'");
        }
        return value;
    }

    public static String optionalString(JsonObject request, String name) {
        JsonElement element = request.get(name);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Field '" + name + "' must be a string");
        }
        return element.getAsString();
    }

    public static boolean optionalBoolean(JsonObject request, String name, boolean defaultValue) {
        JsonElement element = request.get(name);
        if (element == null || element.isJsonNull()) {
            return defaultValue;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isBoolean()) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Field '" + name + "' must be a boolean");
        }
        return element.getAsBoolean();
    }

    public static int optionalInt(JsonObject request, String name, int defaultValue, int min, int max) {
        JsonElement element = request.get(name);
        if (element == null || element.isJsonNull()) {
            return defaultValue;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Field '" + name + "' must be an integer");
        }
        int value;
        try {
            value = element.getAsInt();
        } catch (NumberFormatException e) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Field '" + name + "' must be an integer");
        }
        if (value < min || value > max) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Field '" + name + "' must be between " + min + " and " + max);
        }
        return value;
    }
}
