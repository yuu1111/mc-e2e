package dev.mce2e.protocol;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.TimeUnit;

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
        GameEvents.register(bridge, client, null);
    }

    public static void register(BridgeHttpServer bridge, boolean client, Logs logs) {
        Buffer events = client ? CLIENT : SERVER;
        bridge.register("POST", "/events", events::read);
        bridge.register("POST", "/stream", body -> {
            for (String field : body.keySet()) {
                if (!field.equals("source") && !field.equals("durationMs") && !field.equals("after")) {
                    throw Buffer.invalid(field);
                }
            }
            if (!body.has("source") || !body.get("source").isJsonPrimitive()) {
                throw Buffer.invalid("source");
            }
            return switch (body.get("source").getAsString()) {
                case "events" -> events.open(body, "event");
                case "logs" -> {
                    if (!client || logs == null) {
                        throw Buffer.invalid("logs unavailable");
                    }
                    yield logs.buffer.open(body, "log");
                }
                default -> throw Buffer.invalid("source");
            };
        });
    }

    public static final class Logs {
        private final Buffer buffer = new Buffer();

        public void record(long timeMs, String level, String logger, String message) {
            JsonObject item = new JsonObject();
            item.addProperty("level", level);
            item.addProperty("logger", logger);
            item.addProperty("message", message);
            buffer.append(item, timeMs, level.length() + logger.length() + message.length());
        }
    }

    record Stream(Buffer buffer, String kind, long after, long durationMs) {
        void write(OutputStream output) throws IOException, InterruptedException {
            BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(output, StandardCharsets.UTF_8));
            long end = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(durationMs);
            long cursor = after;
            while (!Thread.currentThread().isInterrupted()) {
                long left = end - System.nanoTime();
                if (left <= 0) {
                    break;
                }
                JsonObject[] batch = buffer.await(cursor, Math.min(left, TimeUnit.SECONDS.toNanos(1)));
                if (batch.length == 0) {
                    if (end - System.nanoTime() <= 0) {
                        break;
                    }
                    line(writer, Map.of("kind", "heartbeat", "seq", cursor));
                }
                for (JsonObject record : batch) {
                    long next = record.get("seq").getAsLong();
                    if (next > cursor + 1) {
                        line(writer, Map.of("kind", "dropped", "seq", next - 1, "count", next - cursor - 1));
                    }
                    JsonObject row = new JsonObject();
                    row.addProperty("kind", kind);
                    record.entrySet().forEach(entry -> row.add(entry.getKey(), entry.getValue()));
                    line(writer, row);
                    cursor = next;
                }
                writer.flush();
            }
            line(writer, Map.of("kind", "end", "seq", cursor));
            writer.flush();
        }

        private static void line(BufferedWriter writer, Object row) throws IOException {
            GSON.toJson(row, writer);
            writer.write(10);
        }
    }

    static final class Buffer {
        private static final int CAPACITY = 4096;
        private static final int CHAR_BUDGET = 32 * 1024 * 1024;
        private record Entry(JsonObject event, int chars) {}
        private final Entry[] entries = new Entry[CAPACITY];
        private int size;
        private int retainedChars;
        private long seq;

        void record(String type, Map<String, ?> data) {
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

        private synchronized Stream open(JsonObject body, String kind) {
            long after = number(body, "after", 0, 0, seq);
            long duration = number(body, "durationMs", 5000, 1, 120000);
            return new Stream(this, kind, after, duration);
        }

        private synchronized JsonObject[] await(long cursor, long nanos) throws InterruptedException {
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

        private static BridgeException invalid(String key) {
            return BridgeException.badRequest(Protocol.INVALID_REQUEST, "Invalid events argument: " + key);
        }
    }
}
