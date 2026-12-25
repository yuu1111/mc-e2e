package dev.mce2e.protocol;

import com.google.gson.JsonObject;

@FunctionalInterface
public interface BridgeHandler {
    Object handle(JsonObject request) throws Exception;
}
