package dev.mce2e.runner.drive;

import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.http.BridgeSettings;
import dev.mce2e.runner.execution.ConditionPoller;
import dev.mce2e.runner.execution.JsonMatcher;
import dev.mce2e.runner.fixture.DedicatedServerManager;
import dev.mce2e.runner.fixture.FixtureManager.PreparedFixture;
import dev.mce2e.runner.fixture.FixtureManager;
import dev.mce2e.runner.fixture.FixtureSetup;
import dev.mce2e.runner.runtime.BridgeClient;
import dev.mce2e.runner.runtime.ProcessDiagnostics;
import dev.mce2e.runner.runtime.ProcessLauncher;
import dev.mce2e.runner.runtime.ProfileManager.PreparedProfile;
import dev.mce2e.runner.runtime.ProfileManager;
import dev.mce2e.runner.runtime.RunnerOptions;
import dev.mce2e.scenario.Scenario;
import dev.mce2e.scenario.fixture.WorldFixture;
import dev.mce2e.scenario.fixture.WorldFixtureParser;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.stream.Stream;

final class DriveLifecycle {
    private DriveLifecycle() {}

    static JsonObject start(Path root, String id, boolean dedicated, boolean headless, Path fixtureFile,
                            RunnerOptions.Loader loader, boolean gradle, Path production, Path serverArgs, boolean testMod, String previous) throws IOException {
        return ProcessDiagnostics.monitor(() -> launch(root, id, dedicated, headless, fixtureFile, loader,
                gradle, production, serverArgs, testMod, previous));
    }

    private static JsonObject launch(Path root, String id, boolean dedicated, boolean headless, Path fixtureFile,
                                     RunnerOptions.Loader loader, boolean gradle, Path production, Path serverArgs, boolean testMod, String previous) throws IOException {
        Path profileDir = root.resolve("profile/drive").resolve(id);
        Path artifacts = root.resolve("artifacts/drive").resolve(id);
        RunnerOptions options = new RunnerOptions(root, null, profileDir, artifacts, id, null, false,
                RunnerOptions.DEFAULT_STARTUP_TIMEOUT_MS, headless, null, false, gradle, production, serverArgs, testMod, loader);
        options.requireServerMode(dedicated);
        if (Files.exists(profileDir, LinkOption.NOFOLLOW_LINKS) || Files.exists(artifacts, LinkOption.NOFOLLOW_LINKS)) {
            throw new FileAlreadyExistsException("drive session " + id);
        }
        if (dedicated && fixtureFile == null) {
            fixtureFile = root.resolve("packages/scenario/worlds/definitions/gameplay.json");
        }
        WorldFixture fixture = fixtureFile == null ? null : WorldFixtureParser.parse(fixtureFile);
        if (fixture != null) {
            if (fixture.source() == WorldFixture.Source.EXISTING) {
                throw new IllegalArgumentException("drive start does not support source=existing");
            }
            options.validateFixtureInputs(fixture);
        }

        Files.createDirectories(artifacts.getParent());
        Files.createDirectories(profileDir.getParent());
        Files.createDirectory(artifacts);
        Files.createDirectory(profileDir);
        PreparedProfile profile = ProfileManager.prepare(profileDir);
        if (previous != null) {
            Path source = root.resolve("profile/drive").resolve(previous).resolve("client/config");
            inheritConfig(source, profile.clientGameDir().resolve("config"));
        }
        Scenario.ServerMode mode = dedicated ? Scenario.ServerMode.DEDICATED : Scenario.ServerMode.INTEGRATED;
        PreparedFixture prepared = fixture == null ? null : FixtureManager.prepare(fixture, options, profile, mode);
        int clientPort = 0;
        int serverPort = 0;
        String clientToken = BridgeSettings.generateToken();
        String serverToken = BridgeSettings.generateToken();
        BridgeClient client = new BridgeClient(profile.clientGameDir().resolve(Protocol.CLIENT_DISCOVERY_FILE),
                "client", clientPort, clientToken);
        Path serverDir = dedicated ? profile.serverGameDir() : profile.clientGameDir();
        BridgeClient server = new BridgeClient(serverDir.resolve(Protocol.SERVER_DISCOVERY_FILE), "server", serverPort, serverToken);
        Process clientProcess = null;
        Process serverProcess = null;
        try {
            String multiplayer = null;
            if (dedicated) {
                DedicatedServerManager.prepare(fixture, profile, 0);
                serverProcess = ProcessLauncher.startServer(options, profile, serverPort, serverToken,
                        DedicatedServerManager.bonusChest(fixture));
                server.waitReady(options.startupTimeoutMs(), serverProcess,
                        serverDir.resolve("logs/latest.log"), profile.serverGradleLog());
                if (!gradle) {
                    DriveOwnership.save(serverDir, "server", serverProcess, server.port(), serverToken);
                }
                serverPort = server.port();
                multiplayer = Protocol.HOST + ":" + DedicatedServerManager.gamePort(server);
            }
            clientProcess = ProcessLauncher.startClient(options, profile, clientPort, clientToken, serverPort, serverToken,
                    prepared == null ? null : prepared.quickPlayWorld(), multiplayer);
            client.waitReady(options.startupTimeoutMs(), clientProcess,
                    profile.clientGameDir().resolve("logs/latest.log"), profile.clientGradleLog());
            if (!gradle) {
                DriveOwnership.save(profile.clientGameDir(), "client", clientProcess, client.port(), clientToken);
            }
            ProcessDiagnostics.phase(fixture == null ? "title" : "fixture");
            if (fixture == null) {
                JsonObject title = new JsonObject();
                title.addProperty("screen", "TitleScreen");
                title.add("overlay", JsonNull.INSTANCE);
                Process process = clientProcess;
                ConditionPoller.await("title screen", 60_000L, () -> {
                    try {
                        return JsonMatcher.matches(title, client.getState());
                    } catch (BridgeClient.BridgeCallException e) {
                        if (!process.isAlive() || Thread.currentThread().isInterrupted()) {
                            throw e;
                        }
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
            result.addProperty("loader", loader.name().toLowerCase(java.util.Locale.ROOT));
            result.addProperty("serverMode", dedicated ? "dedicated" : "integrated");
            result.addProperty("headless", headless);
            result.addProperty(gradle ? "clientLauncherPid" : "clientPid", clientProcess.pid());
            if (dedicated) {
                result.addProperty(gradle ? "serverLauncherPid" : "serverPid", serverProcess.pid());
            }
            result.addProperty("profileDir", profileDir.toString());
            result.addProperty("artifactsDir", artifacts.toString());
            ProcessDiagnostics.check();
            return result;
        } catch (IOException | RuntimeException | Error failure) {
            ProcessDiagnostics.phase("shutdown");
            try {
                if (clientProcess != null && clientProcess.isAlive()) {
                    ProcessLauncher.stopClient(client.discoveryMatchesExpected() ? client : null, clientProcess);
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
        try (Stream<Path> paths = Files.walk(source)) {
            for (Path file : paths.toList()) {
                if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                    continue;
                }
                Path target = destination.resolve(source.relativize(file));
                Files.createDirectories(target.getParent());
                Files.copy(file, target);
            }
        }
    }

    static JsonObject stop(BridgeClient client, BridgeClient server, boolean dedicated) {
        boolean stopServer = dedicated && server != null;
        try {
            if (client != null) {
                client.postData("/quit", new JsonObject(), 10_000L);
            }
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
