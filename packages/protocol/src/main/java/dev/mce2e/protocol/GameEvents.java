package dev.mce2e.protocol;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import java.util.Map;

public final class GameEvents {
    private static final Gson GSON = new Gson();
    private static final Buffer SERVER = new Buffer();
    private static final Buffer CLIENT = new Buffer();

    private GameEvents() {}

    public static void emit(String type, Map<String, ?> data) {
        SERVER.record(type, data);
    }

    public static void emitClient(String type, Map<String, ?> data) {
        CLIENT.record(type, data);
    }

    public static void register(BridgeHttpServer bridge, boolean client) {
        Buffer events = client ? CLIENT : SERVER;
        bridge.register("POST", "/events", events::read);
    }

    static final class Buffer {
        private static final int CAPACITY = 4096;
        private static final int CHAR_BUDGET = 32 * 1024 * 1024;
        private record Entry(JsonObject event, int chars) {}
        private final ArrayDeque<Entry> entries = new ArrayDeque<>();
        private int retainedChars;
        private long seq;

        void record(String type, Map<String, ?> data) {
            if (type == null || type.isBlank() || type.length() > 4096) throw new IllegalArgumentException("Invalid event type");
            JsonObject payload = GSON.toJsonTree(data).getAsJsonObject();
            int chars = payload.toString().length();
            if (chars > 65536) {
                payload = new JsonObject();
                payload.addProperty("truncated", true);
                chars = payload.toString().length();
            }
            synchronized (this) {
                JsonObject event = new JsonObject();
                event.addProperty("seq", ++seq);
                event.addProperty("timeMs", System.currentTimeMillis());
                event.addProperty("type", type);
                event.add("data", payload);
                chars += type.length();
                while (entries.size() >= CAPACITY || retainedChars + chars > CHAR_BUDGET) {
                    retainedChars -= entries.removeFirst().chars();
                }
                entries.addLast(new Entry(event, chars));
                retainedChars += chars;
            }
        }

        synchronized JsonObject read(JsonObject body) {
            long limit = number(body, "limit", 100, 1, 512);
            long after = number(body, "after", 0, 0, Long.MAX_VALUE);
            String type = null;
            if (body.has("type")) {
                if (!body.get("type").isJsonPrimitive() || !body.getAsJsonPrimitive("type").isString()
                        || body.get("type").getAsString().isBlank()) throw invalid("type");
                type = body.get("type").getAsString();
            }
            if (after > seq) throw invalid("after exceeds latest sequence");
            long oldest = seq - entries.size() + 1;
            if (body.has("tail")) {
                if (body.has("after") || body.has("type") || !body.get("tail").isJsonPrimitive()
                        || !body.getAsJsonPrimitive("tail").isBoolean()) throw invalid("tail");
                if (body.get("tail").getAsBoolean()) after = Math.max(0, seq - limit);
            }
            JsonArray events = new JsonArray();
            long next = seq;
            for (Entry entry : entries) {
                JsonObject event = entry.event();
                long index = event.get("seq").getAsLong();
                if (index <= after || type != null && !event.get("type").getAsString().equals(type)) continue;
                events.add(event.deepCopy());
                if (events.size() == limit) {
                    next = index;
                    break;
                }
            }
            JsonObject response = new JsonObject();
            response.addProperty("oldest", oldest);
            response.addProperty("latest", seq);
            response.addProperty("next", next);
            response.addProperty("dropped", Math.max(0, oldest - 1 - after));
            response.add("events", events);
            return response;
        }

        private static long number(JsonObject body, String key, long fallback, long min, long max) {
            if (!body.has(key)) return fallback;
            var value = body.get(key);
            if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) {
                try {
                    long n = value.getAsBigDecimal().longValueExact();
                    if (n >= min && n <= max) return n;
                } catch (ArithmeticException | NumberFormatException ignored) {
                    throw invalid(key);
                }
            }
            throw invalid(key);
        }

        private static BridgeException invalid(String key) {
            return BridgeException.badRequest(Protocol.INVALID_REQUEST, "Invalid events argument: " + key);
        }
    }
}
