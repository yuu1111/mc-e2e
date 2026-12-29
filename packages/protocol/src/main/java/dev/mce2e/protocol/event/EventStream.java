package dev.mce2e.protocol.event;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import dev.mce2e.protocol.http.NdjsonResponse;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.TimeUnit;

record EventStream(EventBuffer buffer, String kind, long after, long durationMs) implements NdjsonResponse {
    private static final Gson GSON = new Gson();

    @Override
    public void write(OutputStream output) throws IOException, InterruptedException {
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
