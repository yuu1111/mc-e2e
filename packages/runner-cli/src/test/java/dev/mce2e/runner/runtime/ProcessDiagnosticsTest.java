package dev.mce2e.runner.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.google.gson.JsonParser;
import dev.mce2e.runner.execution.ConditionPoller;
import dev.mce2e.runner.support.DiagnosticProcess;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProcessDiagnosticsTest {
    @TempDir Path root;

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
        Path classes = Path.of(DiagnosticProcess.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        var process = new ProcessBuilder(ProcessHandle.current().info().command().orElseThrow(),
                "-cp", classes.toString(), DiagnosticProcess.class.getName()).start();
        return ProcessDiagnostics.track(process, options, root, side);
    }
}
