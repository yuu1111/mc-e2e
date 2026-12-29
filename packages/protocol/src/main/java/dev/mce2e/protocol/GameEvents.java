package dev.mce2e.protocol;

import dev.mce2e.protocol.event.EventBuffer;
import dev.mce2e.protocol.event.EventRoutes;
import dev.mce2e.protocol.http.BridgeHttpServer;
import java.util.Map;

public final class GameEvents {
    private static final EventBuffer SERVER = new EventBuffer();
    private static final EventBuffer CLIENT = new EventBuffer();

    private GameEvents() {}

    public static void emit(String type, Map<String, ?> data) {
        SERVER.record(type, data);
    }

    public static void emitClient(String type, Map<String, ?> data) {
        CLIENT.record(type, data);
    }

    public static void register(BridgeHttpServer bridge, boolean client) {
        GameEvents.register(bridge, client, null);
    }

    public static void register(BridgeHttpServer bridge, boolean client, Logs logs) {
        EventRoutes.register(bridge, client ? CLIENT : SERVER, client && logs != null ? logs.buffer : null);
    }

    public static final class Logs {
        private final EventBuffer buffer = new EventBuffer();

        public void record(long timeMs, String level, String logger, String message) {
            buffer.recordLog(timeMs, level, logger, message);
        }
    }
}
