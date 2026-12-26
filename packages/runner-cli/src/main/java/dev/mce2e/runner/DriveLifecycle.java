package dev.mce2e.runner;

import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import dev.mce2e.protocol.BridgeSettings;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.scenario.Scenario;
import dev.mce2e.scenario.WorldFixture;
import dev.mce2e.scenario.WorldFixtureParser;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Set;

final class DriveLifecycle {
    private DriveLifecycle() {}

    static JsonObject start(Path root, String id, boolean dedicated, boolean headless, Path fixtureFile,
                            boolean gradle, Path production, boolean testMod, String previous) throws IOException {
        if (production != null && (gradle || !Files.isRegularFile(production))) {
            throw new IllegalArgumentException("--production-client requires a Java argument file and excludes --gradle-launch");
        }
        Path profileDir = root.resolve("profile/drive").resolve(id);
        Path artifacts = root.resolve("artifacts/drive").resolve(id);
        if (Files.exists(profileDir, LinkOption.NOFOLLOW_LINKS) || Files.exists(artifacts, LinkOption.NOFOLLOW_LINKS)) {
            throw new FileAlreadyExistsException("drive session " + id);
        }
        if (dedicated && fixtureFile == null) {
            fixtureFile = root.resolve("packages/scenario/fixtures/gameplay.json");
        }
        WorldFixture fixture = fixtureFile == null ? null : WorldFixtureParser.parse(fixtureFile);
        if (fixture != null && fixture.source() == WorldFixture.Source.EXISTING) {
            throw new IllegalArgumentException("drive start does not support source=existing");
        }

        Files.createDirectories(artifacts.getParent());
        Files.createDirectories(profileDir.getParent());
        Files.createDirectory(artifacts);
        Files.createDirectory(profileDir);
        var options = new RunnerOptions(root, null, profileDir, artifacts, id, null, false,
                RunnerOptions.DEFAULT_STARTUP_TIMEOUT_MS, headless, null, false, gradle, production, testMod);
        var profile = ProfileManager.prepare(profileDir);
        if (previous != null) {
            Path source = root.resolve("profile/drive").resolve(previous).resolve("client/config");
            inheritConfig(source, profile.clientGameDir().resolve("config"));
        }
        var mode = dedicated ? Scenario.ServerMode.DEDICATED : Scenario.ServerMode.INTEGRATED;
        var prepared = fixture == null ? null : FixtureManager.prepare(fixture, options, profile, mode);
        Set<Integer> ports = new HashSet<>();
        int clientPort = allocatePort(ports);
        int serverPort = allocatePort(ports);
        String clientToken = BridgeSettings.generateToken();
        String serverToken = BridgeSettings.generateToken();
        var client = new BridgeClient(profile.clientGameDir().resolve(Protocol.CLIENT_DISCOVERY_FILE),
                "client", clientPort, clientToken);
        Path serverDir = dedicated ? profile.serverGameDir() : profile.clientGameDir();
        var server = new BridgeClient(serverDir.resolve(Protocol.SERVER_DISCOVERY_FILE), "server", serverPort, serverToken);
        Process clientProcess = null;
        Process serverProcess = null;
        try {
            String multiplayer = null;
            if (dedicated) {
                int minecraftPort = allocatePort(ports);
                DedicatedServerManager.prepare(fixture, profile, minecraftPort);
                serverProcess = ProcessLauncher.startServer(options, profile, serverPort, serverToken,
                        DedicatedServerManager.bonusChest(fixture));
                if (!gradle) DriveOwnership.save(serverDir, "server", serverProcess, serverPort, serverToken);
                server.waitReady(options.startupTimeoutMs(), serverProcess,
                        serverDir.resolve("logs/latest.log"), profile.serverGradleLog());
                multiplayer = Protocol.HOST + ":" + minecraftPort;
            }
            clientProcess = ProcessLauncher.startClient(options, profile, clientPort, clientToken, serverPort, serverToken,
                    prepared == null ? null : prepared.quickPlayWorld(), multiplayer);
            if (!gradle) DriveOwnership.save(profile.clientGameDir(), "client", clientProcess, clientPort, clientToken);
            client.waitReady(options.startupTimeoutMs(), clientProcess,
                    profile.clientGameDir().resolve("logs/latest.log"), profile.clientGradleLog());
            if (fixture == null) {
                JsonObject title = new JsonObject();
                title.addProperty("screen", "TitleScreen");
                title.add("overlay", JsonNull.INSTANCE);
                Process process = clientProcess;
                ConditionPoller.await("title screen", 60_000L, () -> {
                    try {
                        return JsonMatcher.matches(title, client.getState());
                    } catch (BridgeClient.BridgeCallException e) {
                        if (!process.isAlive() || Thread.currentThread().isInterrupted()) throw e;
                        return false;
                    }
                });
            } else {
                new FixtureSetup(client, server, profile, options, fixture, clientProcess, serverProcess, mode)
                        .setup(artifacts, new LinkedHashMap<>());
            }
            JsonObject result = new JsonObject();
            result.addProperty("started", true);
            result.addProperty("launchMode", options.launchMode());
            result.addProperty("serverMode", dedicated ? "dedicated" : "integrated");
            result.addProperty("headless", headless);
            result.addProperty(gradle ? "clientLauncherPid" : "clientPid", clientProcess.pid());
            if (dedicated) result.addProperty(gradle ? "serverLauncherPid" : "serverPid", serverProcess.pid());
            result.addProperty("profileDir", profileDir.toString());
            result.addProperty("artifactsDir", artifacts.toString());
            return result;
        } catch (IOException | RuntimeException | Error failure) {
            try {
                if (clientProcess != null && clientProcess.isAlive()) {
                    ScenarioRunner.stopClient(client.discoveryMatchesExpected() ? client : null, clientProcess);
                }
            } finally {
                if (serverProcess != null && serverProcess.isAlive()) {
                    DedicatedServerManager.stop(server.discoveryMatchesExpected() ? server : null, serverProcess);
                }
            }
            throw failure;
        }
    }

    static void inheritConfig(Path source, Path destination) throws IOException {
        if (!Files.isDirectory(source, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("No client config directory: " + source);
        }
        try (var paths = Files.walk(source)) {
            for (Path file : paths.toList()) {
                if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) continue;
                Path target = destination.resolve(source.relativize(file));
                Files.createDirectories(target.getParent());
                Files.copy(file, target);
            }
        }
    }

    private static int allocatePort(Set<Integer> ports) {
        int port;
        do {
            port = Ports.freeLoopbackPort();
        } while (!ports.add(port));
        return port;
    }

    static JsonObject stop(BridgeClient client, BridgeClient server, boolean dedicated) {
        boolean stopServer = dedicated && server != null;
        try {
            if (client != null) client.postData("/quit", new JsonObject(), 10_000L);
        } finally {
            if (stopServer) {
                JsonObject command = new JsonObject();
                command.addProperty("command", "stop");
                JsonObject response = server.postData("/command", command, 15_000L);
                if (response.has("success") && !response.get("success").getAsBoolean()) {
                    throw new IllegalStateException("Dedicated server rejected stop");
                }
            }
        }
        JsonObject result = new JsonObject();
        result.addProperty("clientQuitRequested", client != null);
        result.addProperty("serverStopRequested", stopServer);
        return result;
    }
}
