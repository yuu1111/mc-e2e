package dev.mce2e.protocol.http;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

final class StreamThreads {
    private StreamThreads() {}

    static ExecutorService workers() {
        return Executors.newVirtualThreadPerTaskExecutor();
    }

    static ThreadFactory timer() {
        return Thread.ofPlatform().daemon().name("mce2e-stream-timeout").factory();
    }
}
