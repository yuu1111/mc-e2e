package dev.mce2e.common.client.observation;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.http.BridgeException;
import dev.mce2e.protocol.http.BridgeHttpServer;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;

public final class Observation {
    private static final List<Sample> PENDING = new ArrayList<>();

    private Observation() {}

    public static void register(BridgeHttpServer server, Function<String, Predicate<String>> modClasses) {
        Path log = Minecraft.getInstance().gameDirectory.toPath().resolve("logs/latest.log");
        server.register("POST", "/waitFrames", request -> sample(request, false));
        server.register("POST", "/bench", request -> sample(request, true));
        server.register("POST", "/logs", request -> ClientLogs.read(log, request, modClasses));
    }

    public static void frame() {
        synchronized (PENDING) {
            if (PENDING.isEmpty()) {
                return;
            }
            long now = System.nanoTime();
            PENDING.removeIf(sample -> sample.recordFrame(now));
        }
    }

    public static JsonObject sample(JsonObject request, boolean bench) {
        if (!request.has("frames")) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "frames is required");
        }
        int frames = positiveInt(request, "frames", 1, 10_000);
        int timeout = positiveInt(request, "timeoutMs", 10_000, 120_000);
        Sample sample = new Sample(frames, bench);
        synchronized (PENDING) {
            PENDING.add(sample);
        }
        boolean complete;
        try {
            complete = sample.done.await(timeout, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return result(false, "interrupted");
        } finally {
            synchronized (PENDING) {
                PENDING.remove(sample);
            }
        }
        JsonObject response = result(complete, complete ? "ok" : "frame timeout");
        response.addProperty("frames", sample.frames);
        if (complete && bench) {
            sample.statistics(response);
        }
        return response;
    }

    public static JsonObject result(boolean success, String reason) {
        JsonObject response = new JsonObject();
        response.addProperty("success", success);
        response.addProperty("reason", reason);
        return response;
    }

    public static int positiveInt(JsonObject request, String name, int fallback, int max) {
        JsonElement value = request.get(name);
        if (value == null) {
            return fallback;
        }
        if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()
                && value.getAsString().matches("[1-9][0-9]{0,5}")) {
            int number = value.getAsInt();
            if (number <= max) {
                return number;
            }
        }
        throw BridgeException.badRequest(Protocol.INVALID_REQUEST, name + " must be an integer in 1.." + max);
    }

    private static final class Sample {
        private final CountDownLatch done = new CountDownLatch(1);
        private final int target;
        private final long[] intervals;
        private long previous;
        private int frames;

        Sample(int target, boolean bench) {
            this.target = target;
            intervals = bench ? new long[target] : null;
        }

        boolean recordFrame(long now) {
            if (intervals != null) {
                if (previous == 0) {
                    previous = now;
                    return false;
                }
                intervals[frames] = now - previous;
                previous = now;
            }
            if (++frames < target) {
                return false;
            }
            done.countDown();
            return true;
        }

        void statistics(JsonObject response) {
            Arrays.sort(intervals);
            double elapsedMs = Arrays.stream(intervals).sum() / 1_000_000.0;
            response.addProperty("elapsedMs", elapsedMs);
            response.addProperty("fps", elapsedMs > 0 ? frames * 1000.0 / elapsedMs : 0);
            response.addProperty("avgFrameMs", elapsedMs / frames);
            response.addProperty("minFrameMs", intervals[0] / 1_000_000.0);
            response.addProperty("p95FrameMs", intervals[(frames * 95 - 1) / 100] / 1_000_000.0);
            response.addProperty("maxFrameMs", intervals[frames - 1] / 1_000_000.0);
        }
    }
}
