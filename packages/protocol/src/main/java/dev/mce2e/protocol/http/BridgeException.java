package dev.mce2e.protocol.http;

import dev.mce2e.protocol.Protocol;
import java.util.Map;

public final class BridgeException extends RuntimeException {
    private final int httpStatus;
    private final String code;
    private final Map<String, Object> details;

    public BridgeException(int httpStatus, String code, String message, Map<String, Object> details) {
        super(message);
        this.httpStatus = httpStatus;
        this.code = code;
        this.details = details;
    }

    public int httpStatus() {
        return httpStatus;
    }

    public String code() {
        return code;
    }

    public Map<String, Object> details() {
        return details;
    }

    public static BridgeException badRequest(String code, String message) {
        return new BridgeException(400, code, message, null);
    }

    public static BridgeException unauthorized() {
        return new BridgeException(401, Protocol.UNAUTHORIZED, "Missing or invalid bearer token", null);
    }

    public static BridgeException notFound(String code, String message) {
        return new BridgeException(404, code, message, null);
    }

    public static BridgeException methodNotAllowed() {
        return new BridgeException(405, Protocol.METHOD_NOT_ALLOWED, "Method not allowed for this path", null);
    }

    public static BridgeException conflict(String code, String message) {
        return new BridgeException(409, code, message, null);
    }

    public static BridgeException payloadTooLarge() {
        return new BridgeException(413, Protocol.PAYLOAD_TOO_LARGE, "Request body is too large", null);
    }

    public static BridgeException unprocessable(String code, String message) {
        return new BridgeException(422, code, message, null);
    }

    public static BridgeException unprocessable(String code, String message, Map<String, Object> details) {
        return new BridgeException(422, code, message, details);
    }

    public static BridgeException timeout(String message) {
        return new BridgeException(504, Protocol.GAME_THREAD_TIMEOUT, message, null);
    }

    public static BridgeException unavailable(String code, String message) {
        return new BridgeException(503, code, message, null);
    }

    public static BridgeException screenshotFailed(String message) {
        return new BridgeException(500, Protocol.SCREENSHOT_FAILED, message, null);
    }

    public static BridgeException internal(String message) {
        return new BridgeException(500, Protocol.INTERNAL_ERROR, message, null);
    }
}
