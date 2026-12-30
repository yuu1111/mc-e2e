package dev.mce2e.protocol.event;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.http.BridgeException;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public final class EventBuffer {
    private static final Gson GSON = new Gson();
    private static final int CAPACITY = 4096;
    private static final int CHAR_BUDGET = 32 * 1024 * 1024;
    private record Entry(JsonObject event, int chars) {}
    private final Entry[] entries = new Entry[CAPACITY];
    private int size;
    private int retainedChars;
    private long seq;

    public void record(String type, Map<String, ?> data) {
        if (type == null || type.isBlank() || type.length() > 4096) {
            throw new IllegalArgumentException("Invalid event type");
        }
        JsonObject payload = GSON.toJsonTree(data).getAsJsonObject();
        int chars = payload.toString().length();
        if (chars > 65536) {
            payload = new JsonObject();
            payload.addProperty("truncated", true);
            chars = payload.toString().length();
        }
        JsonObject event = new JsonObject();
        event.addProperty("type", type);
        event.add("data", payload);
        append(event, System.currentTimeMillis(), chars + type.length());
    }

    public void recordLog(long timeMs, String level, String logger, String message) {
        JsonObject item = new JsonObject();
        item.addProperty("level", level);
        item.addProperty("logger", logger);
        item.addProperty("message", message);
        append(item, timeMs, level.length() + logger.length() + message.length());
    }

    private synchronized void append(JsonObject event, long timeMs, int chars) {
        if (chars > CHAR_BUDGET) {
            throw new IllegalArgumentException("Entry exceeds retention budget");
        }
        while (size >= CAPACITY || retainedChars + chars > CHAR_BUDGET) {
            int first = (int) ((seq - size) % CAPACITY);
            retainedChars -= entries[first].chars();
            entries[first] = null;
            size--;
        }
        event.addProperty("seq", seq + 1);
        event.addProperty("timeMs", timeMs);
        entries[(int) (seq % CAPACITY)] = new Entry(event, chars);
        seq++;
        size++;
        retainedChars += chars;
        notifyAll();
    }

    synchronized EventStream open(JsonObject body, String kind) {
        long after = number(body, "after", 0, 0, seq);
        long duration = number(body, "durationMs", 5000, 1, 120000);
        return new EventStream(this, kind, after, duration);
    }

    synchronized JsonObject[] await(long cursor, long nanos) throws InterruptedException {
        if (seq == cursor) {
            TimeUnit.NANOSECONDS.timedWait(this, nanos);
        }
        long start = Math.max(cursor, seq - size);
        JsonObject[] batch = new JsonObject[(int) Math.min(seq - start, 32)];
        for (int i = 0; i < batch.length; i++) {
            batch[i] = entries[(int) ((start + i) % CAPACITY)].event();
        }
        return batch;
    }

    synchronized JsonObject read(JsonObject body) {
        long limit = number(body, "limit", 100, 1, 512);
        long after = number(body, "after", 0, 0, Long.MAX_VALUE);
        String type = null;
        if (body.has("type")) {
            if (!body.get("type").isJsonPrimitive() || !body.getAsJsonPrimitive("type").isString()
                    || body.get("type").getAsString().isBlank()) {
                throw invalid("type");
            }
            type = body.get("type").getAsString();
        }
        if (after > seq) {
            throw invalid("after exceeds latest sequence");
        }
        long oldest = seq - size + 1;
        if (body.has("tail")) {
            if (body.has("after") || body.has("type") || !body.get("tail").isJsonPrimitive()
                    || !body.getAsJsonPrimitive("tail").isBoolean()) {
                throw invalid("tail");
            }
            if (body.get("tail").getAsBoolean()) {
                after = Math.max(0, seq - limit);
            }
        }
        JsonArray events = new JsonArray();
        long next = seq;
        for (long index = Math.max(oldest, after + 1); index <= seq; index++) {
            JsonObject event = entries[(int) ((index - 1) % CAPACITY)].event();
            if (type != null && !event.get("type").getAsString().equals(type)) {
                continue;
            }
            events.add(GSON.fromJson(event, JsonObject.class));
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
        if (!body.has(key)) {
            return fallback;
        }
        JsonElement value = body.get(key);
        if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) {
            try {
                long n = value.getAsBigDecimal().longValueExact();
                if (n >= min && n <= max) {
                    return n;
                }
            } catch (ArithmeticException | NumberFormatException ignored) {
                throw invalid(key);
            }
        }
        throw invalid(key);
    }

    static BridgeException invalid(String key) {
        return BridgeException.badRequest(Protocol.INVALID_REQUEST, "Invalid events argument: " + key);
    }
}
