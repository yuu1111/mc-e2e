package dev.mce2e.runner.drive;

import com.google.gson.JsonObject;
import dev.mce2e.runner.runtime.BridgeClient;
import dev.mce2e.scenario.json.ObservationJson;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

final class DriveStream {
    private final BufferedWriter writer;
    private long records;

    private DriveStream(BufferedWriter writer) {
        this.writer = writer;
    }

    private record Feed(String name, int track, BridgeClient bridge) {
        Feed {
            if (bridge == null) {
                throw new IllegalArgumentException("No bridge for " + name);
            }
        }
    }

    static JsonObject execute(JsonObject body, BridgeClient client, BridgeClient server, Path root, int timeoutMs)
            throws IOException {
        if (!Set.of("side", "source", "after", "out").containsAll(body.keySet())) {
            throw new IllegalArgumentException("Expected --side, --source, --after or --out");
        }
        String side = body.has("side") ? body.get("side").getAsString() : "both";
        String source = body.has("source") ? body.get("source").getAsString() : "both";
        if (!Set.of("client", "server", "both").contains(side) || !Set.of("events", "logs", "both").contains(source)) {
            throw new IllegalArgumentException("Expected --side client|server|both and --source events|logs|both");
        }
        ArrayList<Feed> feeds = new ArrayList<Feed>();
        if (!source.equals("logs")) {
            if (!side.equals("server")) {
                feeds.add(new Feed("client", 2, client));
            }
            if (!side.equals("client")) {
                feeds.add(new Feed("server", 3, server));
            }
        }
        if (!side.equals("server") && !source.equals("events")) {
            feeds.add(new Feed("logs", 4, client));
        }
        if (feeds.isEmpty()) {
            throw new IllegalArgumentException("Logs require the client");
        }
        long after = 0;
        if (body.has("after")) {
            if (feeds.size() != 1) {
                throw new IllegalArgumentException("--after requires a single feed");
            }
            try {
                after = body.get("after").getAsBigDecimal().longValueExact();
            } catch (ArithmeticException e) {
                throw new IllegalArgumentException("Expected integer --after", e);
            }
            if (after < 0) {
                throw new IllegalArgumentException("Expected nonnegative --after");
            }
        }
        if (!body.has("out") || body.get("out").getAsString().isBlank()) {
            throw new IllegalArgumentException("Missing --out");
        }
        Path output = root.resolve(body.get("out").getAsString()).toAbsolutePath().normalize();
        Files.createDirectories(output.getParent());
        try (BufferedWriter writer = Files.newBufferedWriter(output, StandardOpenOption.CREATE_NEW)) {
            writer.write("{\"traceEvents\":[");
            DriveStream trace = new DriveStream(writer);
            try {
                JsonObject result = trace.capture(feeds, after, timeoutMs);
                result.addProperty("path", output.toString());
                result.addProperty("records", trace.records);
                return result;
            } finally {
                writer.write("]}\n");
            }
        }
    }

    private JsonObject capture(List<Feed> feeds, long after, int durationMs) throws IOException {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(durationMs + 5000L);
        JsonObject result = new JsonObject();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            ExecutorCompletionService<JsonObject> completed = new ExecutorCompletionService<JsonObject>(executor);
            try {
                for (Feed feed : feeds) {
                    completed.submit(() -> receive(feed, after, durationMs));
                }
                for (int i = 0; i < feeds.size(); i++) {
                    Future<JsonObject> task = completed.poll(deadline - System.nanoTime(), TimeUnit.NANOSECONDS);
                    if (task == null) {
                        throw new IOException("Stream did not finish before deadline");
                    }
                    JsonObject summary = task.get();
                    result.add(summary.remove("feed").getAsString(), summary);
                }
            } catch (ExecutionException e) {
                if (e.getCause() instanceof BridgeClient.BridgeCallException call) {
                    throw call;
                }
                throw new IOException("Stream failed: " + e.getCause().getMessage(), e.getCause());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("Stream interrupted", e);
            } finally {
                executor.shutdownNow();
            }
        }
        return result;
    }

    private JsonObject receive(Feed feed, long after, int durationMs) throws IOException, InterruptedException {
        boolean logs = feed.name.equals("logs");
        JsonObject request = new JsonObject();
        request.addProperty("source", logs ? "logs" : "events");
        request.addProperty("after", after);
        request.addProperty("durationMs", durationMs);
        long count = 0;
        long dropped = 0;
        long cursor = after;
        try (BufferedReader reader = feed.bridge.openStream(request, durationMs + 5000L)) {
            for (String line; (line = reader.readLine()) != null;) {
                JsonObject entry = ObservationJson.parse(line).getAsJsonObject();
                String kind = entry.get("kind").getAsString();
                long seq = entry.get("seq").getAsLong();
                long advance = switch (kind) {
                    case "end", "heartbeat" -> 0;
                    case "dropped" -> entry.get("count").getAsLong();
                    default -> 1;
                };
                if (seq != cursor + advance || advance < 0 || (kind.equals("dropped") && advance == 0)) {
                    throw new IOException("Inconsistent " + feed.name + " sequence " + seq + " after " + cursor);
                }
                cursor = seq;
                switch (kind) {
                    case "end" -> {
                        JsonObject result = new JsonObject();
                        result.addProperty("feed", feed.name);
                        result.addProperty("next", seq);
                        result.addProperty("count", count);
                        result.addProperty("dropped", dropped);
                        return result;
                    }
                    case "heartbeat" -> {}
                    case "dropped" -> {
                        dropped += entry.get("count").getAsLong();
                        emit(feed, "dropped", System.currentTimeMillis(), entry);
                    }
                    default -> {
                        if (!kind.equals(logs ? "log" : "event")) {
                            throw new IOException("Unexpected " + kind);
                        }
                        emit(feed, entry.get(logs ? "level" : "type").getAsString(), entry.get("timeMs").getAsLong(), entry);
                        count++;
                    }
                }
            }
        }
        throw new IOException(feed.name + " stream closed before end");
    }

    private synchronized void emit(Feed feed, String name, long timeMs, JsonObject entry) throws IOException {
        JsonObject row = new JsonObject();
        row.addProperty("name", name);
        row.addProperty("cat", feed.name);
        row.addProperty("pid", 1);
        row.addProperty("tid", feed.track);
        row.addProperty("ts", Math.multiplyExact(timeMs, 1000L));
        row.addProperty("ph", "i");
        row.addProperty("s", "t");
        row.add("args", entry);
        if (records++ > 0) {
            writer.write(",\n");
        }
        writer.write(row.toString());
        writer.flush();
    }
}
