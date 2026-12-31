package dev.mce2e.runner.drive;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import dev.mce2e.protocol.http.BridgeHttpServer;
import dev.mce2e.protocol.http.BridgeSettings;
import dev.mce2e.runner.runtime.BridgeClient;
import dev.mce2e.runner.support.DiagnosticProcess;
import dev.mce2e.runner.runtime.RunnerOptions;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DriveLifecycleTest {
    @TempDir Path root;
    private final List<BridgeHttpServer> bridges = new ArrayList<>();
    private final List<String> requests = new CopyOnWriteArrayList<>();

    @ParameterizedTest
    @ValueSource(strings = {"client", "server"})
    void driveRetainsAnEarlyExitWithoutCopyingSecrets(String side) throws Exception {
        Path classes = Path.of(DiagnosticProcess.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        Path direct = Files.createDirectories(root.resolve("build/packages/fabric/direct"));
        Files.writeString(direct.resolve(side + ".args"), "-cp \"" + classes.toString().replace('\\', '/')
                + "\" " + DiagnosticProcess.class.getName() + " --secret private-value");
        Path fixture = Files.writeString(root.resolve("fixture.json"), """
                {"source":"new","worldName":"test-world","generation":{"seed":1,"worldType":"flat",
                "structures":false,"bonusChest":false,"gameMode":"creative","difficulty":"normal","allowCheats":true}}
                """);
        var error = assertThrows(BridgeClient.BridgeStartupException.class, () ->
                DriveLifecycle.start(root, "probe", side.equals("server"), true, fixture, RunnerOptions.Loader.FABRIC,
                        false, null, null, false, null));
        String text = Files.readString(root.resolve("profile/drive/probe/" + side + "-exit.json"));
        assertFalse((error.getMessage() + text).contains("private-value"));
        assertFalse(text.contains("--secret"));
        var data = JsonParser.parseString(text).getAsJsonObject();
        assertEquals(side + "-start", data.get("phase").getAsString());
        assertEquals("game", data.get("pidKind").getAsString());
        assertEquals(23, data.get("exitCode").getAsInt());
        assertEquals("0x00000017", data.get("exitHex").getAsString());
        assertTrue(error.getMessage().contains(side + " process " + data.get("pid").getAsLong()));
        Instant.parse(data.get("detectedAt").getAsString());
        assertTrue(data.get("jvmCrashFile").getAsBoolean());
        assertEquals(27, data.getAsJsonObject("startupMarkers").get("first-frame").getAsLong());
        assertEquals("617.42", data.get("driverVersion").getAsString());
        assertEquals("3.4.14", data.get("sdlVersion").getAsString());
        assertTrue(data.getAsJsonArray("launcherTail").toString().contains("BindException"));
        assertEquals(20, data.getAsJsonArray("latestTail").size());
        assertTrue(data.get("processors").getAsInt() > 0);
        assertTrue(data.get("totalMemoryBytes").getAsLong() > 0);
    }

    @AfterEach
    void closeBridges() {
        bridges.forEach(BridgeHttpServer::stop);
    }

    @Test
    void configTransferCopiesSettingsWithoutSharingFilesOrSessionCredentials() throws IOException {
        Path original = Files.createDirectories(root.resolve("old/client/config/ui"));
        Path setting = Files.writeString(original.resolve("mode.ini"), "enabled");
        Files.writeString(root.resolve("old/client/mce2e-client.json"), "secret");
        Path client = root.resolve("new/client");
        DriveLifecycle.inheritConfig(original.getParent(), client.resolve("config"));
        Path copy = client.resolve("config/ui/mode.ini");
        assertEquals("enabled", Files.readString(copy));
        Files.writeString(copy, "disabled");
        assertEquals("enabled", Files.readString(setting));
        assertFalse(Files.exists(client.resolve("mce2e-client.json")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"profile", "artifacts"})
    void duplicateIdPreservesBothTrees(String existing) throws IOException {
        Path dir = Files.createDirectories(root.resolve(existing + "/drive/session"));
        Path marker = Files.writeString(dir.resolve("marker"), "keep");
        assertThrows(FileAlreadyExistsException.class,
                () -> DriveLifecycle.start(root, "session", false, true, null, RunnerOptions.Loader.NEOFORGE, false, null, null, false, null));
        assertEquals("keep", Files.readString(marker));
        String other = existing.equals("profile") ? "artifacts" : "profile";
        assertFalse(Files.exists(root.resolve(other + "/drive/session")));
    }

    @Test
    void existingWorldIsRejectedEvenWithDestructiveConsent() throws IOException {
        Path fixture = Files.writeString(root.resolve("existing.json"), """
                {"source":"existing","worldName":"old-copy","existingWorld":"saves/old","acknowledgeDestructive":true}
                """);
        var failure = assertThrows(IllegalArgumentException.class,
                () -> DriveLifecycle.start(root, "session", false, true, fixture, RunnerOptions.Loader.NEOFORGE, false, null, null, false, null));
        assertTrue(failure.getMessage().contains("source=existing"));
        assertFalse(Files.exists(root.resolve("profile/drive/session")));
    }

    @Test
    void dedicatedDefaultsToGameplayBeforeLaunchingServer() throws IOException {
        Path fixtures = Files.createDirectories(root.resolve("packages/scenario/worlds/definitions"));
        Files.writeString(fixtures.resolve("gameplay.json"), """
                {"source":"new","worldName":"gameplay-test","generation":{
                  "seed":9527,"worldType":"flat","structures":false,"bonusChest":false,
                  "gameMode":"creative","difficulty":"normal","allowCheats":true}}
                """);
        var failure = assertThrows(IOException.class,
                () -> DriveLifecycle.start(root, "session", true, true, null, RunnerOptions.Loader.NEOFORGE, false, null, null, false, null));
        assertTrue(failure.getMessage().contains("Missing server launch arguments"));
        String properties = Files.readString(root.resolve("profile/drive/session/server/server.properties"));
        assertTrue(properties.contains("level-seed=9527"));
        assertTrue(Files.isDirectory(root.resolve("artifacts/drive/session")));
    }

    @Test
    void integratedStopsThroughClientOnly() throws IOException {
        DriveLifecycle.stop(bridge("client"), bridge("server"), false);
        assertEquals(List.of("quit"), requests);
    }

    @Test
    void dedicatedStopsBothSides() throws IOException {
        DriveLifecycle.stop(bridge("client"), bridge("server"), true);
        assertEquals(List.of("quit", "stop"), requests);
    }

    @Test
    void dedicatedCanStopAfterClientExited() throws IOException {
        DriveLifecycle.stop(null, bridge("server"), true);
        assertEquals(List.of("stop"), requests);
    }

    @Test
    void dedicatedStopStillReportsCommandRejection() throws IOException {
        var server = bridge("server", false);
        var failure = assertThrows(IllegalStateException.class, () -> DriveLifecycle.stop(null, server, true));
        assertEquals("Dedicated server rejected stop", failure.getMessage());
    }

    private BridgeClient bridge(String side) throws IOException {
        return bridge(side, true);
    }

    private BridgeClient bridge(String side, boolean acceptStop) throws IOException {
        var settings = new BridgeSettings(side, 0, BridgeSettings.generateToken(), root.resolve(side + ".json"));
        var bridge = new BridgeHttpServer(settings, "test", "1");
        bridges.add(bridge);
        if (side.equals("client")) {
            bridge.register("POST", "/quit", body -> {
                requests.add("quit");
                return Map.of();
            });
        } else {
            bridge.register("POST", "/command", body -> {
                requests.add(body.get("command").getAsString());
                if (acceptStop) {
                    Thread.startVirtualThread(bridge::stop).join(100);
                }
                return Map.of("success", acceptStop);
            });
        }
        return new BridgeClient(settings.discoveryFile(), side, bridge.start(), settings.token());
    }
}
