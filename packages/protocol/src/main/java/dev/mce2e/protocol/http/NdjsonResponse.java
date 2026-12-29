package dev.mce2e.protocol.http;

import java.io.IOException;
import java.io.OutputStream;

public interface NdjsonResponse {
    long durationMs();

    void write(OutputStream output) throws IOException, InterruptedException;
}
