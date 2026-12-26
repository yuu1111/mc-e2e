package dev.mce2e.client;

import com.google.gson.JsonObject;
import dev.mce2e.protocol.BridgeException;
import dev.mce2e.protocol.BridgeHttpServer;
import dev.mce2e.protocol.MainThreadExecutor;
import dev.mce2e.protocol.Protocol;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

public final class FrameControl {
    private static long frame;
    private static boolean paused;
    private static long deadline;
    private static CompletableFuture<Map<String, Object>> pending;

    private FrameControl() {}

    static void register(BridgeHttpServer server, MainThreadExecutor mainThread) {
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Post event) -> rendered());
        server.register("POST", "/frame", request -> {
            var reply = mainThread.call(() -> submit(request));
            try {
                return reply.get(Protocol.CLIENT_TIMEOUT_MS, TimeUnit.MILLISECONDS);
            } catch (TimeoutException e) {
                reply.cancel(false);
                throw BridgeException.timeout("Frame step did not finish");
            } catch (InterruptedException e) {
                reply.cancel(false);
                Thread.currentThread().interrupt();
                throw BridgeException.internal("Interrupted waiting for a frame");
            } catch (ExecutionException e) {
                throw BridgeException.internal("Frame step failed");
            }
        });
    }

    private static CompletableFuture<Map<String, Object>> submit(JsonObject request) {
        var op = request.get("op");
        if (op == null || !op.isJsonPrimitive() || !op.getAsJsonPrimitive().isString()
                || !Set.of("op", "autoResumeMs").containsAll(request.keySet())
                || (request.has("autoResumeMs") && !op.getAsString().equals("pause"))) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Expected frame op; autoResumeMs only applies to pause");
        }
        expire();
        switch (op.getAsString()) {
            case "status" -> {}
            case "resume" -> resume();
            case "pause" -> {
                int millis = Observation.positiveInt(request, "autoResumeMs", 30_000, 120_000);
                if (pending != null) return CompletableFuture.completedFuture(result(false, "step_pending"));
                paused = true;
                deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(millis);
            }
            case "step" -> {
                if (!paused) return CompletableFuture.completedFuture(result(false, "not_paused"));
                if (pending != null) return CompletableFuture.completedFuture(result(false, "step_pending"));
                pending = new CompletableFuture<>();
                return pending;
            }
            default -> throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Unknown frame op");
        }
        return CompletableFuture.completedFuture(result(true, "ok"));
    }

    public static boolean skipRender(boolean normalTick) {
        if (!paused) return false;
        // Loading and window transitions can require a redraw before the next task is serviced.
        if (!normalTick) resume();
        expire();
        return paused && pending == null;
    }

    private static void expire() {
        if (pending != null && pending.isCancelled()) pending = null;
        if (paused && deadline - System.nanoTime() <= 0) resume();
    }

    private static void resume() {
        paused = false;
        if (pending != null) {
            pending.complete(result(false, "resumed"));
            pending = null;
        }
    }

    private static void rendered() {
        frame++;
        if (pending != null) {
            pending.complete(result(true, "ok"));
            pending = null;
        }
    }

    private static Map<String, Object> result(boolean success, String reason) {
        long remaining = paused ? Math.max(0, TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime())) : 0;
        return Map.of("success", success, "reason", reason, "paused", paused, "frame", frame, "remainingMs", remaining);
    }
}
