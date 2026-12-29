package dev.mce2e.runner.execution;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce2e.runner.runtime.BridgeClient;
import java.util.List;
import java.util.concurrent.TimeUnit;

public final class TickRecording {
    private TickRecording() {}

    public static JsonObject capture(BridgeClient client, BridgeClient server, JsonObject args, long timeout) {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeout);
        JsonObject pos = new JsonObject();
        for (String axis : List.of("x", "y", "z")) {
            pos.add(axis, args.get(axis));
        }
        JsonObject query = new JsonObject();
        query.add("id", args.get("id"));
        String key = args.get("field").getAsString();
        int frames = args.get("frames").getAsInt();
        JsonObject step = new JsonObject();
        step.addProperty("command", "tick step 1");
        JsonObject frame = new JsonObject();
        frame.addProperty("mode", "frames");
        frame.addProperty("frames", 1);
        frame.addProperty("settleFrames", args.has("settleFrames") ? args.get("settleFrames").getAsInt() : 2);
        JsonObject check = new JsonObject();
        check.addProperty("mode", "status");
        JsonObject result = client.postData("/record", check, remaining(deadline));
        if (result.get("frames").getAsInt() + frames > 600) {
            throw new IllegalArgumentException("Too many frames");
        }
        if (!server.getData("/state", remaining(deadline)).get("tickFrozen").getAsBoolean()) {
            throw new IllegalArgumentException("Freeze server ticks before recording");
        }
        JsonObject start = server.postData("/inspect", pos, remaining(deadline));
        if (!start.get("success").getAsBoolean()) {
            throw new IllegalArgumentException(start.get("reason").getAsString());
        }
        JsonElement initial = start.getAsJsonObject("state").get(key);
        if (initial == null || !initial.isJsonPrimitive() || !initial.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("Expected a numeric server counter: " + key);
        }
        long base = initial.getAsBigDecimal().longValueExact();
        JsonArray samples = new JsonArray();
        for (int i = 0; i <= frames; i++) {
            if (i > 0 && !server.postData("/command", step, remaining(deadline)).get("success").getAsBoolean()) {
                throw new IllegalStateException("Server rejected tick step");
            }
            JsonObject expected = new JsonObject();
            expected.addProperty(key, Math.addExact(base, i));
            ConditionPoller.await("server and semantic counter " + expected, remaining(deadline), 25, () -> {
                JsonObject state = server.postData("/inspect", pos, remaining(deadline));
                if (!JsonMatcher.matches(expected, state.get("state"))) {
                    return false;
                }
                JsonObject ui = client.postData("/semantic", query, remaining(deadline));
                return ui.has("semantic") && JsonMatcher.matches(expected, ui.getAsJsonObject("semantic").get("state"));
            });
            if (i == 0) {
                continue;
            }
            result = client.postData("/record", frame, remaining(deadline));
            samples.add(expected);
        }
        result.add("samples", samples);
        return result;
    }

    private static long remaining(long deadline) {
        long ms = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
        if (ms <= 0) {
            throw new IllegalStateException("Tick recording timed out");
        }
        return ms;
    }
}
