package dev.mce2e.v1_20_1.protocol.http;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

final class StreamThreads {
    private StreamThreads() {}

    static ExecutorService workers() {
        return Executors.newFixedThreadPool(4, daemon("mce2e-stream"));
    }

    static ThreadFactory timer() {
        return daemon("mce2e-stream-timeout");
    }

    private static ThreadFactory daemon(String name) {
        return task -> {
            Thread thread = new Thread(task, name);
            thread.setDaemon(true);
            return thread;
        };
    }
}
