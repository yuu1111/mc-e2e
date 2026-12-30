package dev.mce2e.protocol.event;

import dev.mce2e.protocol.http.BridgeHttpServer;

public final class EventRoutes {
    private EventRoutes() {}

    public static void register(BridgeHttpServer bridge, EventBuffer events, EventBuffer logs) {
        bridge.register("POST", "/events", events::read);
        bridge.register("POST", "/stream", body -> {
            for (java.util.Map.Entry<String, com.google.gson.JsonElement> entry : body.entrySet()) {
                String field = entry.getKey();
                if (!field.equals("source") && !field.equals("durationMs") && !field.equals("after")) {
                    throw EventBuffer.invalid(field);
                }
            }
            if (!body.has("source") || !body.get("source").isJsonPrimitive()) {
                throw EventBuffer.invalid("source");
            }
            return switch (body.get("source").getAsString()) {
                case "events" -> events.open(body, "event");
                case "logs" -> {
                    if (logs == null) {
                        throw EventBuffer.invalid("logs unavailable");
                    }
                    yield logs.open(body, "log");
                }
                default -> throw EventBuffer.invalid("source");
            };
        });
    }
}
