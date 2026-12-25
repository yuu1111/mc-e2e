package dev.mce2e.protocol;

public final class Protocol {
    private Protocol() {}

    public static final String VERSION = "1";
    public static final String HOST = "127.0.0.1";
    public static final String AUTH_HEADER = "Authorization";
    public static final String AUTH_PREFIX = "Bearer ";
    public static final String ENV_CLIENT_PREFIX = "MCE2E_CLIENT";
    public static final String ENV_SERVER_PREFIX = "MCE2E_SERVER";
    public static final String CLIENT_DISCOVERY_FILE = "mce2e-client.json";
    public static final String SERVER_DISCOVERY_FILE = "mce2e-server.json";
    public static final long CLIENT_TIMEOUT_MS = 5_000L;
    public static final long SERVER_TIMEOUT_MS = 10_000L;
    public static final long SCREENSHOT_TIMEOUT_MS = 15_000L;
    public static final int MAX_BODY_BYTES = 1 << 20;
    public static final int MAX_SCREENSHOT_BYTES = 16 * 1024 * 1024;
    public static final int MAX_SETTLE_FRAMES = 120;

    public static final String INVALID_REQUEST = "INVALID_REQUEST";
    public static final String UNAUTHORIZED = "UNAUTHORIZED";
    public static final String NOT_FOUND = "NOT_FOUND";
    public static final String METHOD_NOT_ALLOWED = "METHOD_NOT_ALLOWED";
    public static final String PAYLOAD_TOO_LARGE = "PAYLOAD_TOO_LARGE";
    public static final String GAME_THREAD_TIMEOUT = "GAME_THREAD_TIMEOUT";
    public static final String GAME_THREAD_UNAVAILABLE = "GAME_THREAD_UNAVAILABLE";
    public static final String NO_SCREEN = "NO_SCREEN";
    public static final String ELEMENT_NOT_FOUND = "ELEMENT_NOT_FOUND";
    public static final String AMBIGUOUS_TARGET = "AMBIGUOUS_TARGET";
    public static final String ELEMENT_DISABLED = "ELEMENT_DISABLED";
    public static final String NOT_CLICKABLE = "NOT_CLICKABLE";
    public static final String NOT_TEXT_INPUT = "NOT_TEXT_INPUT";
    public static final String UNKNOWN_KEY = "UNKNOWN_KEY";
    public static final String NO_SERVER = "NO_SERVER";
    public static final String NO_PLAYER = "NO_PLAYER";
    public static final String SCREENSHOT_TOO_LARGE = "SCREENSHOT_TOO_LARGE";
    public static final String SCREENSHOT_FAILED = "SCREENSHOT_FAILED";
    public static final String SCREENSHOT_IN_PROGRESS = "SCREENSHOT_IN_PROGRESS";
    public static final String INTERNAL_ERROR = "INTERNAL_ERROR";
}
