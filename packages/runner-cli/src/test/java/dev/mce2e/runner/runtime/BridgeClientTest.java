package dev.mce2e.runner.runtime;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import dev.mce2e.protocol.http.BinaryResponse;
import dev.mce2e.protocol.http.BridgeHttpServer;
import dev.mce2e.protocol.http.BridgeSettings;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BridgeClientTest {
    private static final String TOKEN = "runner-test-token";

    @TempDir
    Path tempDir;

    private BridgeHttpServer server;
    private Path discoveryFile;
    private int port;

    @BeforeEach
    void setUp() throws Exception {
        discoveryFile = tempDir.resolve("mce2e-client.json");
        BridgeSettings settings = new BridgeSettings("client", 0, TOKEN, discoveryFile);
        server = new BridgeHttpServer(settings, "fake_mod", "0.0.1");
        server.register("GET", "/state", request -> Map.of("screen", "TitleScreen", "inWorld", false));
        server.register("GET", "/screen", request -> Map.of("screen", "TitleScreen", "root", Map.of("path", "screen")));
        server.register("POST", "/echo", request -> request);
        server.register("POST", "/screenshot", request -> new BinaryResponse(
                new byte[] {1, 2, 3}, "image/png", Map.of("X-Mce2e-Width", "2", "X-Mce2e-Height", "3", "X-Mce2e-Sha256", "abc")));
        port = server.start();
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop();
        }
    }

    @Test
    void aCleanExitBeforeBridgeStartupIsStillAFailure() throws Exception {
        var executable = Path.of(System.getProperty("java.home"), "bin", ProcessLauncher.isWindows() ? "java.exe" : "java");
        var child = new ProcessBuilder(executable.toString(), "-version").redirectError(ProcessBuilder.Redirect.DISCARD).start();
        assertEquals(0, child.waitFor());
        var client = new BridgeClient(discoveryFile, "client", port, TOKEN);
        var failure = assertThrows(BridgeClient.BridgeStartupException.class,
                () -> client.waitReady(1000, child, null, null));
        assertTrue(failure.getMessage().contains("client process " + child.pid() + " exited with code 0 (0x00000000)"));
    }

    @Test
    void waitsForHealthAndCallsEndpoints() {
        BridgeClient client = new BridgeClient(discoveryFile, "client", port, TOKEN);
        client.waitReady(2000, null, null, null);
        assertTrue(client.discoveryMatchesExpected());
        JsonObject state = client.getState();
        assertEquals("TitleScreen", state.get("screen").getAsString());
        assertEquals("TitleScreen", client.getScreen().get("screen").getAsString());

        JsonObject request = new JsonObject();
        request.addProperty("hello", "world");
        JsonObject echoed = client.postData("/echo", request, 2000);
        assertEquals("world", echoed.get("hello").getAsString());

        BridgeClient.Screenshot screenshot = client.postScreenshot(new JsonObject(), 2000);
        assertArrayEquals(new byte[] {1, 2, 3}, screenshot.png());
        assertEquals("2", screenshot.header("X-Mce2e-Width"));
    }

    @Test
    void dynamicPortIsPinnedOnlyAfterMatchingDiscovery() throws Exception {
        var client = new BridgeClient(discoveryFile, "client", 0, TOKEN);
        var original = java.nio.file.Files.readString(discoveryFile);
        java.nio.file.Files.writeString(discoveryFile, original.replace(TOKEN, "other"));
        assertTrue(!client.discoveryMatchesExpected());
        assertEquals(0, client.port());
        java.nio.file.Files.writeString(discoveryFile, original);
        client.waitReady(2000, null, null, null);
        assertEquals(port, client.port());
        var changed = com.google.gson.JsonParser.parseString(original).getAsJsonObject();
        changed.addProperty("port", port == 65535 ? 65534 : port + 1);
        java.nio.file.Files.writeString(discoveryFile, changed.toString());
        assertTrue(!client.discoveryMatchesExpected());
        assertEquals(port, client.port());
    }

    @Test
    void waitReadyTimesOutOnWrongToken() {
        BridgeClient client = new BridgeClient(discoveryFile, "client", port, "wrong-token");
        BridgeClient.BridgeStartupException error = assertThrows(BridgeClient.BridgeStartupException.class,
                () -> client.waitReady(50, null, null, null));
        assertTrue(error.getMessage().contains("Timed out"));
        assertTrue(!error.getMessage().contains("wrong-token"));
    }
}
