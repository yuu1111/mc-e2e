package dev.mce2e.protocol.execution;

import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.http.BridgeException;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

public final class MainThreadExecutor {
    private final Consumer<Runnable> scheduler;
    private final long timeoutMillis;

    public MainThreadExecutor(Consumer<Runnable> scheduler, long timeoutMillis) {
        this.scheduler = scheduler;
        this.timeoutMillis = timeoutMillis;
    }

    public <T> T call(Callable<T> action) {
        CompletableFuture<T> future = new CompletableFuture<>();
        try {
            scheduler.accept(() -> {
                try {
                    future.complete(action.call());
                } catch (Throwable t) {
                    future.completeExceptionally(t);
                }
            });
        } catch (RuntimeException e) {
            throw BridgeException.unavailable(Protocol.GAME_THREAD_UNAVAILABLE, "Game thread rejected the task");
        }
        try {
            return future.get(timeoutMillis, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            future.cancel(false);
            throw BridgeException.timeout("Game thread did not complete the operation within " + timeoutMillis + " ms");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw BridgeException.internal("Interrupted while waiting for the game thread");
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof BridgeException bridgeException) {
                throw bridgeException;
            }
            if (cause instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            if (cause instanceof Error error) {
                throw error;
            }
            throw new RuntimeException(cause);
        }
    }
}
