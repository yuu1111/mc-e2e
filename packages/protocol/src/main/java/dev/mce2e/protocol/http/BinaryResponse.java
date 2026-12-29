package dev.mce2e.protocol.http;

import java.util.Map;

public record BinaryResponse(byte[] data, String contentType, Map<String, String> headers) {
    public BinaryResponse {
        if (data == null || contentType == null) {
            throw new NullPointerException("data and contentType are required");
        }
        headers = headers == null ? Map.of() : Map.copyOf(headers);
    }
}
