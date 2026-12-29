package dev.mce2e.runner.execution;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.math.BigDecimal;
import java.util.Map;

public final class JsonMatcher {
    private JsonMatcher() {}

    public static boolean matches(JsonElement expected, JsonElement actual) {
        if (expected == null || expected.isJsonNull()) {
            return actual == null || actual.isJsonNull();
        }
        if (actual == null || actual.isJsonNull()) {
            return false;
        }
        if (expected.isJsonObject()) {
            if (!actual.isJsonObject()) {
                return false;
            }
            JsonObject expectedObject = expected.getAsJsonObject();
            JsonObject actualObject = actual.getAsJsonObject();
            for (Map.Entry<String, JsonElement> entry : expectedObject.entrySet()) {
                if (!matches(entry.getValue(), actualObject.get(entry.getKey()))) {
                    return false;
                }
            }
            return true;
        }
        if (expected.isJsonArray()) {
            if (!actual.isJsonArray()) {
                return false;
            }
            JsonArray expectedArray = expected.getAsJsonArray();
            JsonArray actualArray = actual.getAsJsonArray();
            if (expectedArray.size() != actualArray.size()) {
                return false;
            }
            for (int i = 0; i < expectedArray.size(); i++) {
                if (!matches(expectedArray.get(i), actualArray.get(i))) {
                    return false;
                }
            }
            return true;
        }
        if (expected.isJsonPrimitive() && actual.isJsonPrimitive()) {
            JsonPrimitive expectedPrimitive = expected.getAsJsonPrimitive();
            JsonPrimitive actualPrimitive = actual.getAsJsonPrimitive();
            if (expectedPrimitive.isNumber() && actualPrimitive.isNumber()) {
                return new BigDecimal(expectedPrimitive.getAsString()).compareTo(new BigDecimal(actualPrimitive.getAsString())) == 0;
            }
            return expectedPrimitive.equals(actualPrimitive);
        }
        return expected.equals(actual);
    }
}
