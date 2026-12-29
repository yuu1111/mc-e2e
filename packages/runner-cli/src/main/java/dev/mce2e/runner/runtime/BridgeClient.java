package dev.mce2e.runner.runtime;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.scenario.json.ObservationJson;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class BridgeClient {
    private static final Gson GSON = new Gson();
    private static final long POLL_INTERVAL_MS = 200L;

    private final Path discoveryFile;
    private final String expectedSide;
    private volatile int expectedPort;
    private final String token;
    private final HttpClient http;

    public BridgeClient(Path discoveryFile, String expectedSide, int expectedPort, String token) {
        this.discoveryFile = discoveryFile;
        this.expectedSide = expectedSide;
        this.expectedPort = expectedPort;
        this.token = token;
        this.http = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(3))
                .build();
    }

    public void waitReady(long timeoutMs, Process process, Path latestLog, Path gradleLog) {
        long deadline = System.nanoTime() + timeoutMs * 1_000_000L;
        String lastError = "discovery file not found";
        while (System.nanoTime() < deadline) {
            ProcessDiagnostics.check();
            if (process != null && !process.isAlive()) {
                throw new BridgeStartupException(exitMessage(process) + " while waiting for the " + expectedSide + " bridge.");
            }
            try {
                if (Files.isRegularFile(discoveryFile)) {
                    JsonObject discovery = JsonParser.parseString(Files.readString(discoveryFile, StandardCharsets.UTF_8)).getAsJsonObject();
                    if (matchesDiscovery(discovery)) {
                        JsonObject health = getData("/health", 3000);
                        if (Protocol.VERSION.equals(string(health, "protocolVersion")) && expectedSide.equals(string(health, "side"))) {
                            return;
                        }
                        lastError = "health response did not match the expected protocol version and side";
                    } else {
                        lastError = "discovery file does not match the expected side, host, port, and token";
                    }
                }
            } catch (Exception e) {
                lastError = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            }
            try {
                Thread.sleep(POLL_INTERVAL_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new BridgeStartupException("Interrupted while waiting for the " + expectedSide + " bridge");
            }
        }
        ProcessDiagnostics.check();
        throw new BridgeStartupException("Timed out after " + timeoutMs + " ms waiting for the " + expectedSide
                + " bridge: " + lastError + "\n" + logTail(latestLog, gradleLog, 25));
    }

    public String exitMessage(Process process) {
        int code = process.exitValue();
        return expectedSide + " process " + process.pid() + " exited with code " + code
                + " (0x%08X)".formatted(code) + " at " + java.time.Instant.now();
    }

    public int port() {
        return expectedPort;
    }

    private synchronized boolean matchesDiscovery(JsonObject discovery) {
        int port = discovery.get("port").getAsInt();
        boolean valid = Protocol.VERSION.equals(string(discovery, "protocolVersion"))
                && expectedSide.equals(string(discovery, "side"))
                && Protocol.HOST.equals(string(discovery, "host"))
                && port > 0 && port <= 65535
                && (expectedPort == 0 || port == expectedPort)
                && discovery.has("token")
                && token.equals(discovery.get("token").getAsString());
        if (valid) {
            expectedPort = port;
        }
        return valid;
    }

    public boolean discoveryMatchesExpected() {
        try {
            if (!Files.isRegularFile(discoveryFile)) {
                return false;
            }
            JsonObject discovery = JsonParser.parseString(Files.readString(discoveryFile, StandardCharsets.UTF_8)).getAsJsonObject();
            return matchesDiscovery(discovery);
        } catch (Exception e) {
            return false;
        }
    }

    public JsonObject getState() {
        return getData("/state", 10_000);
    }

    public JsonObject getScreen() {
        return getData("/screen", 10_000);
    }

    public JsonObject getData(String path, long timeoutMs) {
        HttpResponse<String> response = sendString("GET", path, null, timeoutMs);
        return parseData(response.statusCode(), response.body());
    }

    public JsonObject postData(String path, JsonObject body, long timeoutMs) {
        HttpResponse<String> response = sendString("POST", path, body, timeoutMs);
        return parseData(response.statusCode(), response.body());
    }

    public BufferedReader openStream(JsonObject request, long timeoutMs) throws IOException, InterruptedException {
        HttpRequest post = requestBuilder("/stream", timeoutMs)
                .setHeader("Accept", "application/x-ndjson")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(request), StandardCharsets.UTF_8)).build();
        HttpResponse<InputStream> response = http.send(post, HttpResponse.BodyHandlers.ofInputStream());
        InputStream body = response.body();
        if (response.statusCode() != 200) {
            try (body) {
                throw errorFromBody(response.statusCode(), new String(body.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return new BufferedReader(new InputStreamReader(body, StandardCharsets.UTF_8));
    }

    public Screenshot postScreenshot(JsonObject body, long timeoutMs) {
        HttpRequest request = requestBuilder("/screenshot", timeoutMs)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(body), StandardCharsets.UTF_8))
                .build();
        try {
            HttpResponse<byte[]> response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 200) {
                throw errorFromBody(response.statusCode(), new String(response.body(), StandardCharsets.UTF_8));
            }
            Map<String, String> headers = new LinkedHashMap<>();
            response.headers().map().forEach((key, values) -> {
                if (!values.isEmpty()) {
                    headers.put(key.toLowerCase(Locale.ROOT), values.get(0));
                }
            });
            return new Screenshot(response.body(), headers);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BridgeCallException(0, "INTERRUPTED", "Screenshot request was interrupted");
        } catch (IOException e) {
            throw new BridgeCallException(0, "CONNECTION_ERROR", "Screenshot request failed: " + e.getMessage());
        }
    }

    private HttpResponse<String> sendString(String method, String path, JsonObject body, long timeoutMs) {
        HttpRequest.Builder builder = requestBuilder(path, timeoutMs);
        if (body == null) {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            builder.header("Content-Type", "application/json");
            builder.method(method, HttpRequest.BodyPublishers.ofString(GSON.toJson(body), StandardCharsets.UTF_8));
        }
        try {
            return http.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BridgeCallException(0, "INTERRUPTED", "HTTP request was interrupted");
        } catch (IOException e) {
            throw new BridgeCallException(0, "CONNECTION_ERROR", "HTTP request failed: " + e.getMessage());
        }
    }

    private HttpRequest.Builder requestBuilder(String path, long timeoutMs) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + expectedPort + path))
                .timeout(Duration.ofMillis(timeoutMs))
                .header(Protocol.AUTH_HEADER, Protocol.AUTH_PREFIX + token)
                .header("Accept", "application/json");
    }

    private JsonObject parseData(int status, String body) {
        JsonObject envelope;
        try {
            JsonElement element = ObservationJson.parse(body);
            if (!element.isJsonObject()) {
                throw errorFromBody(status, body);
            }
            envelope = element.getAsJsonObject();
        } catch (JsonParseException e) {
            throw new BridgeCallException(status, "INVALID_RESPONSE", "Bridge returned invalid JSON");
        }
        if (status != 200 || !envelope.has("ok") || !envelope.get("ok").getAsBoolean()) {
            throw errorFromBody(status, body);
        }
        JsonElement data = envelope.get("data");
        if (data == null || !data.isJsonObject()) {
            throw new BridgeCallException(status, "INVALID_RESPONSE", "Bridge response did not contain a data object");
        }
        return data.getAsJsonObject();
    }

    private BridgeCallException errorFromBody(int status, String body) {
        try {
            JsonObject envelope = JsonParser.parseString(body).getAsJsonObject();
            JsonObject error = envelope.getAsJsonObject("error");
            String code = error.get("code").getAsString();
            String message = error.get("message").getAsString();
            return new BridgeCallException(status, code, message);
        } catch (Exception e) {
            return new BridgeCallException(status, "HTTP_" + status, "Bridge returned an unexpected error response");
        }
    }

    private static String string(JsonObject object, String name) {
        JsonElement element = object.get(name);
        return element == null || element.isJsonNull() ? null : element.getAsString();
    }

    static String logTail(Path latestLog, Path gradleLog, int lineCount) {
        String tail = tail(latestLog, lineCount);
        if (tail != null) {
            return tail;
        }
        tail = tail(gradleLog, lineCount);
        return tail == null ? "(no client log available)" : tail;
    }

    public static String tail(Path file, int lineCount) {
        if (file == null || !Files.isRegularFile(file)) {
            return null;
        }
        try {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            int from = Math.max(0, lines.size() - lineCount);
            return String.join(System.lineSeparator(), lines.subList(from, lines.size()));
        } catch (IOException e) {
            return "(could not read log: " + e.getMessage() + ")";
        }
    }

    public record Screenshot(byte[] png, Map<String, String> headers) {
        public String header(String name) {
            return headers.get(name.toLowerCase(Locale.ROOT));
        }
    }

    public static final class BridgeCallException extends RuntimeException {
        private final int status;
        private final String code;

        public BridgeCallException(int status, String code, String message) {
            super(code + (status == 0 ? "" : " (HTTP " + status + ")") + ": " + message);
            this.status = status;
            this.code = code;
        }

        public int status() {
            return status;
        }

        public String code() {
            return code;
        }
    }

    public static final class BridgeStartupException extends RuntimeException {
        public BridgeStartupException(String message) {
            super(message);
        }
    }
}
