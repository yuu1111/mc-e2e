package dev.mce2e.runner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ProcessDiagnosticsTest {
    @TempDir Path root;

    @ParameterizedTest
    @ValueSource(strings = {"client", "server"})
    void driveRetainsAnEarlyExitWithoutCopyingSecrets(String side) throws Exception {
        Path classes = Path.of(Child.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        Path direct = Files.createDirectories(root.resolve("packages/fabric/build/direct"));
        Files.writeString(direct.resolve(side + ".args"), "-cp \"" + classes.toString().replace('\\', '/')
                + "\" " + Child.class.getName() + " --secret private-value");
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

    @Test
    void aDeadPeerInterruptsPollingButACleanShutdownIsNotReported() throws Exception {
        var options = new RunnerOptions(root, null, root, null, "probe", null, false, 1000);
        ProcessDiagnostics.monitor(() -> {
            Process client = child(options, "client");
            try {
                Process server = child(options, "server");
                ProcessDiagnostics.phase("steps");
                server.getOutputStream().close();
                assertEquals(0, server.waitFor());
                var error = assertThrows(BridgeClient.BridgeStartupException.class, () ->
                        ConditionPoller.await("client", 10_000, () -> fail("server exit was missed")));
                assertTrue(error.getMessage().contains("server process " + server.pid()));
            } finally {
                ProcessDiagnostics.phase("shutdown");
                client.getOutputStream().close();
            }
            assertEquals(0, client.waitFor());
            return null;
        });
        var report = JsonParser.parseString(Files.readString(root.resolve("server-exit.json"))).getAsJsonObject();
        assertEquals("steps", report.get("phase").getAsString());
        assertFalse(Files.exists(root.resolve("client-exit.json")));
    }

    private Process child(RunnerOptions options, String side) throws Exception {
        Path classes = Path.of(Child.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        var process = new ProcessBuilder(ProcessHandle.current().info().command().orElseThrow(),
                "-cp", classes.toString(), Child.class.getName()).start();
        return ProcessDiagnostics.track(process, options, root, side);
    }

    public static class Child {
        public static void main(String[] args) throws IOException {
            if (args.length == 0) {
                System.in.read();
                return;
            }
            System.out.println("[main/INFO] java.net.BindException: token=private-value --secret");
            Files.createFile(Path.of("hs_err_pid42.log"));
            Path logs = Files.createDirectories(Path.of("logs"));
            Files.writeString(logs.resolve("latest.log"), "mc-e2e startup: first-frame 27 ms after launch\n"
                    + "[INFO] Using graphics backend Vulkan, using drivers: 1.4.351 NVIDIA 617.42\n"
                    + "[INFO] SDL revision: SDL-3.4.14-62f10da\n"
                    + "[INFO] Using graphics backend Vulkan, using drivers: private-value\n"
                    + "Authorization: Bearer private-value /private-value C:\\private-value\n".repeat(30));
            System.exit(23);
        }
    }
}
