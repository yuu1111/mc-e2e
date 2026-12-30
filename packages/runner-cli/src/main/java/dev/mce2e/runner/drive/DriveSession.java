package dev.mce2e.runner.drive;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.runner.runtime.BridgeClient;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

record DriveSession(String profile, Endpoint client, Endpoint server, boolean dedicated) {
    record Endpoint(BridgeClient bridge, ProcessHandle process) {}

    static List<DriveSession> find(Path root, String id, String profile) throws IOException {
        List<DriveSession> found = new ArrayList<>();
        if (profile != null) {
            Path dir = root.resolve(profile).normalize();
            if (hasDiscovery(dir)) {
                add(found, root, dir, dir, dir);
            } else {
                inspectProfile(found, root, dir);
            }
        } else if (id != null) {
            inspectProfile(found, root, root.resolve("profile/drive").resolve(id));
        } else {
            Path base = root.resolve("profile/drive");
            if (Files.isDirectory(base)) {
                try (Stream<Path> dirs = Files.list(base)) {
                    for (Path dir : dirs.sorted().toList()) {
                        inspectProfile(found, root, dir);
                    }
                }
            }
            for (String side : List.of("client", "server")) {
                for (Path game : List.of(root.resolve("packages/agents/agent-" + side + "/run"),
                        root.resolve("packages/loaders/fabric/run/" + side))) {
                    add(found, root, game, game, game);
                }
            }
        }
        return found;
    }

    private static boolean hasDiscovery(Path path) {
        return Files.isRegularFile(path.resolve(Protocol.CLIENT_DISCOVERY_FILE))
                || Files.isRegularFile(path.resolve(Protocol.SERVER_DISCOVERY_FILE));
    }

    private static void inspectProfile(List<DriveSession> found, Path root, Path dir) {
        Path client = dir.resolve("client");
        Path server = dir.resolve("server");
        add(found, root, dir, client, Files.isRegularFile(server.resolve(Protocol.SERVER_DISCOVERY_FILE)) ? server : client);
    }

    private static void add(List<DriveSession> found, Path root, Path dir, Path clientDir, Path serverDir) {
        Endpoint client = connect(clientDir.resolve(Protocol.CLIENT_DISCOVERY_FILE), "client");
        Endpoint server = connect(serverDir.resolve(Protocol.SERVER_DISCOVERY_FILE), "server");
        if (client == null && server == null) {
            return;
        }
        String label = (dir.startsWith(root) ? root.relativize(dir) : dir).toString().replace((char) 92, '/');
        boolean dedicated = !clientDir.equals(serverDir) || (server != null && !Files.exists(clientDir.resolve(Protocol.CLIENT_DISCOVERY_FILE)));
        found.add(new DriveSession(label, client, server, dedicated));
    }

    private static Endpoint connect(Path path, String side) {
        if (!Files.isRegularFile(path)) {
            return null;
        }
        try {
            JsonObject info = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            ProcessHandle process = ProcessHandle.of(info.get("pid").getAsLong()).orElseThrow();
            Instant started = Instant.parse(info.get("startedAt").getAsString());
            if (!process.isAlive() || process.info().startInstant().filter(t -> t.isAfter(started.plusSeconds(1))).isPresent()) {
                return null;
            }
            int port = info.get("port").getAsInt();
            String token = info.get("token").getAsString();
            if (port < 1 || port > 65535 || token.isBlank()) {
                return null;
            }
            BridgeClient bridge = new BridgeClient(path, side, port, token);
            if (!bridge.discoveryMatchesExpected()) {
                return null;
            }
            JsonObject health = bridge.getData("/health", 2000);
            if (!Protocol.VERSION.equals(health.get("protocolVersion").getAsString())
                    || !side.equals(health.get("side").getAsString())) {
                return null;
            }
            return new Endpoint(bridge, process);
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
    }

    JsonObject describe() {
        JsonObject data = new JsonObject();
        data.addProperty("profile", profile);
        data.addProperty("client", client != null);
        data.addProperty("server", server != null);
        data.addProperty("dedicated", dedicated);
        return data;
    }

    JsonObject execute(String verb, JsonObject args, Path root) throws IOException {
        BridgeClient c = client == null ? null : client.bridge();
        BridgeClient s = server == null ? null : server.bridge();
        if (!verb.equals("stop") && !verb.equals("quit")) {
            return DriveActions.execute(verb, args, c, s, root);
        }
        if (!args.isEmpty()) {
            throw new IllegalArgumentException("stop/quit takes no action options");
        }
        if (!dedicated && client == null) {
            throw new IOException("Cannot stop integrated session: client unavailable");
        }
        JsonObject result = DriveLifecycle.stop(c, s, dedicated);
        if (client != null) {
            awaitExit(client.process());
        }
        if (server != null && dedicated) {
            awaitExit(server.process());
        }
        return result;
    }

    private static void awaitExit(ProcessHandle process) throws IOException {
        if (!process.isAlive()) {
            return;
        }
        try {
            process.onExit().get(30, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Shutdown wait interrupted", e);
        } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException e) {
            throw new IOException("Could not confirm JVM exit within 30 seconds", e);
        }
    }
}
