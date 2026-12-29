package dev.mce2e.runner.drive;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.http.BridgeHttpServer;
import dev.mce2e.protocol.http.BridgeSettings;
import dev.mce2e.runner.execution.ConditionPoller;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DriveOwnershipTest {
    @TempDir Path dir;

    @Test
    void onlyMatchingDiscoveryAndOriginalJvmCanBeStopped() throws Exception {
        String token = BridgeSettings.generateToken();
        Path discovery = dir.resolve(Protocol.CLIENT_DISCOVERY_FILE);
        Path owner = dir.resolve("mce2e-client-owner.json");
        String classpath = location(Child.class) + File.pathSeparator + location(BridgeHttpServer.class)
                + File.pathSeparator + location(Gson.class);
        Process child = new ProcessBuilder(ProcessHandle.current().info().command().orElseThrow(),
                "-cp", classpath, Child.class.getName(), discovery.toString(), token)
                .redirectError(ProcessBuilder.Redirect.INHERIT).start();
        try {
            ConditionPoller.await("child bridge", 10_000, 25, () -> Files.exists(discovery) || !child.isAlive());
            String original = Files.readString(discovery);
            int port = JsonParser.parseString(original).getAsJsonObject().get("port").getAsInt();
            assertThrows(IOException.class, () -> DriveOwnership.force(dir, "client"));
            DriveOwnership.save(dir, "client", child, port, token);
            String receipt = Files.readString(owner);
            assertFalse(receipt.contains(token));
            for (var mutation : Map.of("token", "other", "port", port == 65535 ? 1 : port + 1,
                    "side", "server", "pid", ProcessHandle.current().pid(), "startedAt", "1970-01-01T00:00:00Z").entrySet()) {
                var altered = JsonParser.parseString(original).getAsJsonObject();
                altered.add(mutation.getKey(), new Gson().toJsonTree(mutation.getValue()));
                Files.writeString(discovery, altered.toString());
                assertThrows(IOException.class, () -> DriveOwnership.force(dir, "client"), mutation.getKey());
                assertTrue(child.isAlive());
            }
            Files.writeString(discovery, original);
            var stale = JsonParser.parseString(receipt).getAsJsonObject();
            stale.addProperty("startInstant", "1970-01-01T00:00:00Z");
            Files.writeString(owner, stale.toString());
            assertThrows(IOException.class, () -> DriveOwnership.force(dir, "client"));
            assertTrue(child.isAlive());
            Files.writeString(owner, receipt);
            DriveOwnership.force(dir, "client");
            assertFalse(child.toHandle().isAlive());
        } finally {
            child.destroyForcibly().waitFor(5, TimeUnit.SECONDS);
        }
    }

    private static String location(Class<?> type) throws Exception {
        return Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
    }

    public static class Child {
        public static void main(String[] args) throws IOException {
            var settings = new BridgeSettings("client", 0, args[1], Path.of(args[0]));
            new BridgeHttpServer(settings, "mce2e_client", "test").start();
            System.in.read();
        }
    }
}
