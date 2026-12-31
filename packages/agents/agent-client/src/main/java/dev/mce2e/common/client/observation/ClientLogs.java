package dev.mce2e.common.client.observation;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce2e.protocol.GameEvents;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.http.BridgeException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;

public final class ClientLogs {
    private static final int MAX_BYTES = 1 << 20;
    private static final List<String> LEVELS = List.of("TRACE", "DEBUG", "INFO", "WARN", "ERROR", "FATAL");
    private static final Pattern ENTRY = Pattern.compile(
            "^\\[([^]]+)] \\[[^]]+/([A-Z]+)] \\[([^]/]+)(?:/([^]]*))?]: (.*)$");
    private static final Pattern SENSITIVE = Pattern.compile(
            "(?i)token|bearer|authorization|password|secret|api[-_]?key|cookie|session id|private key");
    private static final Pattern PATH = Pattern.compile("[A-Za-z]:[/\\\\]|\\\\\\\\|(?:^|[\\s=:(\"\'])/");

    private ClientLogs() {}

    public static GameEvents.Logs stream() {
        return StreamHolder.LOGS;
    }

    private static long timestamp(LogEvent event) {
        return event.getTimeMillis();
    }

    private static final class StreamHolder {
        private static final GameEvents.Logs LOGS = install();

        private static GameEvents.Logs install() {
            if (!(LogManager.getRootLogger() instanceof Logger root)) {
                return null;
            }
            GameEvents.Logs logs = new GameEvents.Logs();
            @SuppressWarnings("deprecation")
            AbstractAppender appender = new AbstractAppender("mc-e2e-log-stream", null, null, true) {
                @Override
                public void append(LogEvent event) {
                    logs.record(timestamp(event), safe(event.getLevel().name()),
                            safe(String.valueOf(event.getLoggerName())), safe(String.valueOf(event.getMessage().getFormattedMessage())));
                }
            };
            appender.start();
            root.addAppender(appender);
            return logs;
        }
    }

    static JsonObject read(Path path, JsonObject request, Function<String, Predicate<String>> modClasses) {
        int limit = Observation.positiveInt(request, "limit", 40, 4096);
        if (request.has("raw") && (!request.get("raw").isJsonPrimitive()
                || !request.getAsJsonPrimitive("raw").isBoolean())) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "raw must be a boolean");
        }
        boolean raw = request.has("raw") && request.get("raw").getAsBoolean();
        String level = option(request, "level", "TRACE").toUpperCase(Locale.ROOT);
        int minimum = LEVELS.indexOf(level);
        if (minimum < 0) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Unknown log level");
        }
        String mod = option(request, "mod", "").toLowerCase(Locale.ROOT);
        Predicate<String> classes = mod.isEmpty() ? logger -> true : modClasses.apply(mod);
        ArrayDeque<JsonObject> matches = new ArrayDeque<>();
        boolean truncated;
        try (FileChannel file = FileChannel.open(path)) {
            long size = file.size();
            truncated = size > MAX_BYTES;
            ByteBuffer bytes = ByteBuffer.allocate((int) Math.min(size, MAX_BYTES));
            file.position(size - bytes.capacity());
            while (bytes.hasRemaining() && file.read(bytes) > 0) {}
            String tail = StandardCharsets.UTF_8.decode(bytes.flip()).toString();
            tail.lines().skip(truncated ? 1 : 0).forEach(line -> {
                Matcher entry = ENTRY.matcher(line);
                if (!entry.matches() || LEVELS.indexOf(entry.group(2)) < minimum) {
                    return;
                }
                String logger = entry.group(3);
                String marker = entry.group(4);
                if (!logger.toLowerCase(Locale.ROOT).contains(mod) && !classes.test(logger)
                        && (marker == null || !marker.equalsIgnoreCase(mod))) {
                    return;
                }
                JsonObject item = new JsonObject();
                item.addProperty("time", raw ? entry.group(1) : safe(entry.group(1)));
                item.addProperty("level", entry.group(2));
                item.addProperty("logger", raw ? logger : safe(logger));
                if (marker != null && !marker.isEmpty()) {
                    item.addProperty("marker", raw ? marker : safe(marker));
                }
                item.addProperty("message", raw ? entry.group(5) : safe(entry.group(5)));
                if (matches.size() == limit) {
                    matches.removeFirst();
                }
                matches.addLast(item);
            });
        } catch (IOException e) {
            return Observation.result(false, "client log unavailable");
        }
        JsonObject response = Observation.result(true, "ok");
        JsonArray entries = new JsonArray();
        matches.forEach(entries::add);
        response.add("entries", entries);
        response.addProperty("count", entries.size());
        response.addProperty("tailOnly", truncated);
        response.addProperty("raw", raw);
        return response;
    }

    private static String option(JsonObject request, String name, String fallback) {
        JsonElement value = request.get(name);
        if (value == null) {
            return fallback;
        }
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()
                || value.getAsString().isBlank() || value.getAsString().length() > 128) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, name + " must contain 1..128 characters");
        }
        return value.getAsString();
    }

    private static String safe(String value) {
        if (SENSITIVE.matcher(value).find() || PATH.matcher(value).find()) {
            return "[redacted]";
        }
        return value.length() <= 1024 ? value : value.substring(0, 1024) + "…";
    }
}
