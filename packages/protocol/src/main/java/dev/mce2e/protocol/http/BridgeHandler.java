package dev.mce2e.protocol.http;

import com.google.gson.JsonObject;

@FunctionalInterface
public interface BridgeHandler {
    Object handle(JsonObject request) throws Exception;
}
