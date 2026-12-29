package dev.mce2e.protocol.http;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mce2e.protocol.GameEvents;
import dev.mce2e.protocol.Protocol;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BridgeHttpServerTest {
    private static final String TOKEN = "test-token-123";

    @TempDir
    Path tempDir;

    private BridgeHttpServer server;
    private final GameEvents.Logs logs = new GameEvents.Logs();
    private int port;
    private final HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    @BeforeEach
    void setUp() throws Exception {
        BridgeSettings settings = new BridgeSettings("client", 0, TOKEN, tempDir.resolve("mce2e-test.json"));
        server = new BridgeHttpServer(settings, "test_mod", "0.2.0");
        server.register("GET", "/echo", request -> Map.of("message", "ok"));
        server.register("POST", "/echo", request -> request);
        server.register("POST", "/binary", request -> new BinaryResponse(
                new byte[] {1, 2, 3}, "image/png", Map.of("X-Test", "yes")));
        server.register("POST", "/error", request -> {
            throw BridgeException.unprocessable("TEST_ERROR", "bad element", Map.of("matches", List.of("screen/1", "screen/2")));
        });
        server.register("POST", "/boom", request -> {
            throw new RuntimeException("boom");
        });
        GameEvents.register(server, true, logs);
        port = server.start();
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop();
        }
    }

    @Test
    void healthRequiresBearerToken() throws Exception {
        HttpResponse<String> missing = send("GET", "/health", null, null);
        assertEquals(401, missing.statusCode());
        assertError(missing, Protocol.UNAUTHORIZED);

        HttpResponse<String> wrong = send("GET", "/health", null, "wrong-token");
        assertEquals(401, wrong.statusCode());
        assertError(wrong, Protocol.UNAUTHORIZED);

        HttpResponse<String> valid = send("GET", "/health", null, TOKEN);
        assertEquals(200, valid.statusCode());
        JsonObject body = json(valid);
        assertTrue(body.get("ok").getAsBoolean());
        JsonObject data = body.getAsJsonObject("data");
        assertEquals("1", data.get("protocolVersion").getAsString());
        assertEquals("client", data.get("side").getAsString());
        assertEquals("test_mod", data.get("modId").getAsString());
        assertEquals("0.2.0", data.get("modVersion").getAsString());
    }

    @Test
    void successUsesCommonEnvelope() throws Exception {
        HttpResponse<String> response = send("GET", "/echo", null, TOKEN);
        assertEquals(200, response.statusCode());
        JsonObject body = json(response);
        assertTrue(body.get("ok").getAsBoolean());
        assertEquals("ok", body.getAsJsonObject("data").get("message").getAsString());
    }

    @Test
    void binaryResponseIsNotWrappedInJson() throws Exception {
        HttpResponse<byte[]> response = sendBytes("POST", "/binary", "{}", TOKEN);
        assertEquals(200, response.statusCode());
        assertEquals("image/png", response.headers().firstValue("Content-Type").orElse(""));
        assertEquals("yes", response.headers().firstValue("X-Test").orElse(""));
        assertArrayEquals(new byte[] {1, 2, 3}, response.body());
    }

    @Test
    void errorUsesCommonEnvelope() throws Exception {
        HttpResponse<String> response = send("POST", "/error", "{}", TOKEN);
        assertEquals(422, response.statusCode());
        JsonObject body = json(response);
        assertFalse(body.get("ok").getAsBoolean());
        JsonObject error = body.getAsJsonObject("error");
        assertEquals("TEST_ERROR", error.get("code").getAsString());
        assertEquals("bad element", error.get("message").getAsString());
        JsonArray matches = error.getAsJsonObject("details").getAsJsonArray("matches");
        assertEquals(2, matches.size());
        assertEquals("screen/1", matches.get(0).getAsString());
    }

    @Test
    void unknownRouteAndWrongMethodUseCommonErrors() throws Exception {
        HttpResponse<String> notFound = send("GET", "/missing", null, TOKEN);
        assertEquals(404, notFound.statusCode());
        assertError(notFound, Protocol.NOT_FOUND);

        HttpResponse<String> methodNotAllowed = send("DELETE", "/echo", null, TOKEN);
        assertEquals(405, methodNotAllowed.statusCode());
        assertError(methodNotAllowed, Protocol.METHOD_NOT_ALLOWED);
    }

    @Test
    void invalidJsonIsBadRequest() throws Exception {
        HttpResponse<String> malformed = send("POST", "/echo", "{bad", TOKEN);
        assertEquals(400, malformed.statusCode());
        assertError(malformed, Protocol.INVALID_REQUEST);

        HttpResponse<String> notObject = send("POST", "/echo", "[]", TOKEN);
        assertEquals(400, notObject.statusCode());
        assertError(notObject, Protocol.INVALID_REQUEST);
    }

    @Test
    void unhandledExceptionUsesInternalErrorEnvelope() throws Exception {
        HttpResponse<String> response = send("POST", "/boom", "{}", TOKEN);
        assertEquals(500, response.statusCode());
        assertError(response, Protocol.INTERNAL_ERROR);
    }

    @Test
    void discoveryFileIsWrittenAndRemovedOnStop() throws Exception {
        Path discovery = tempDir.resolve("mce2e-test.json");
        assertTrue(Files.exists(discovery));
        JsonObject data = JsonParser.parseString(Files.readString(discovery)).getAsJsonObject();
        assertEquals("1", data.get("protocolVersion").getAsString());
        assertEquals("client", data.get("side").getAsString());
        assertEquals("127.0.0.1", data.get("host").getAsString());
        assertEquals(port, data.get("port").getAsInt());
        assertEquals(TOKEN, data.get("token").getAsString());
        assertEquals("test_mod", data.get("modId").getAsString());
        assertEquals("0.2.0", data.get("modVersion").getAsString());
        assertNotNull(data.get("startedAt"));

        server.stop();
        assertFalse(Files.exists(discovery));
    }

    @Test
    void customEventsAreAuthenticatedAndSeparatedByLogicalSide() throws Exception {
        GameEvents.emit("test:craft", Map.of("value", 1));
        GameEvents.emitClient("test:craft", Map.of("value", 7));
        String query = "{\"type\":\"test:craft\"}";
        assertEquals(401, send("POST", "/events", query, null).statusCode());
        var response = send("POST", "/events", query, TOKEN);
        var events = JsonParser.parseString(response.body()).getAsJsonObject().getAsJsonObject("data").getAsJsonArray("events");
        assertEquals(1, events.size());
        assertEquals(7, events.get(0).getAsJsonObject().getAsJsonObject("data").get("value").getAsInt());
        assertEquals(400, send("POST", "/events", "{\"after\":-1}", TOKEN).statusCode());
    }

    @Test
    @org.junit.jupiter.api.Timeout(10)
    void liveSubscriptionContinuesAfterHistoryAndLeavesHealthAvailable() throws Exception {
        String body = "{\"source\":\"logs\",\"durationMs\":5000}";
        assertEquals(401, send("POST", "/stream", body, null).statusCode());
        logs.record(10, "INFO", "test", "same");
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/stream"))
                .header("Authorization", "Bearer " + TOKEN).POST(HttpRequest.BodyPublishers.ofString(body)).build();
        try (var first = client.send(request, HttpResponse.BodyHandlers.ofLines()).body();
             var second = client.send(request, HttpResponse.BodyHandlers.ofLines()).body()) {
            var lines = first.map(line -> JsonParser.parseString(line).getAsJsonObject())
                    .filter(row -> row.get("kind").getAsString().equals("log")).iterator();
            var history = lines.next();
            assertEquals(1, history.get("seq").getAsInt());
            assertEquals(200, send("GET", "/health", null, TOKEN).statusCode());
            logs.record(11, "INFO", "test", "same");
            var live = lines.next();
            assertEquals(2, live.get("seq").getAsInt());
            assertEquals(11, live.get("timeMs").getAsInt());
            assertEquals(history.get("message"), live.get("message"));
        }
    }

    @Test
    void streamRejectsFutureCursorAndReportsLossBeforeResuming() throws Exception {
        var query = new JsonObject();
        query.addProperty("source", "logs");
        query.addProperty("durationMs", 200);
        query.addProperty("after", 1);
        assertEquals(400, send("POST", "/stream", query.toString(), TOKEN).statusCode());
        for (int i = 0; i < 4100; i++) logs.record(i, "INFO", "test", "x");
        query.addProperty("after", 4099);
        var response = send("POST", "/stream", query.toString(), TOKEN);
        assertTrue(response.headers().firstValue("Content-Type").orElseThrow().startsWith("application/x-ndjson"));
        var rows = response.body().lines().map(line -> JsonParser.parseString(line).getAsJsonObject()).toList();
        assertEquals(4100, rows.getFirst().get("seq").getAsLong());
        assertEquals("end", rows.getLast().get("kind").getAsString());
        assertEquals(4100, rows.getLast().get("seq").getAsLong());
        query.addProperty("after", 1);
        var gap = send("POST", "/stream", query.toString(), TOKEN).body().lines().findFirst().orElseThrow();
        assertEquals(JsonParser.parseString("{kind:dropped,count:3,seq:4}"), JsonParser.parseString(gap));
    }

    private HttpResponse<String> send(String method, String path, String body, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path));
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            builder.header("Content-Type", "application/json");
        }
        builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<byte[]> sendBytes(String method, String path, String body, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path));
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        builder.header("Content-Type", "application/json");
        builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    private static JsonObject json(HttpResponse<String> response) {
        return JsonParser.parseString(response.body()).getAsJsonObject();
    }

    private static void assertError(HttpResponse<String> response, String expectedCode) {
        JsonObject body = json(response);
        assertFalse(body.get("ok").getAsBoolean());
        JsonObject error = body.getAsJsonObject("error");
        assertEquals(expectedCode, error.get("code").getAsString());
        assertFalse(error.get("message").getAsString().isBlank());
    }
}
