package dev.mce2e.runner;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.http.BridgeSettings;
import dev.mce2e.scenario.Scenario;
import dev.mce2e.scenario.ScenarioStep;
import dev.mce2e.scenario.WorldFixture;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ScenarioRunner {
    private final RunnerOptions options;

    public ScenarioRunner(RunnerOptions options) {
        this.options = options;
    }

    public int run(Scenario scenario, Path scenarioPath, WorldFixture fixture) {
        return ProcessDiagnostics.monitor(() -> runScenario(scenario, scenarioPath, fixture));
    }

    private int runScenario(Scenario scenario, Path scenarioPath, WorldFixture fixture) {
        try {
            options.requireServerMode(scenario.serverMode() == Scenario.ServerMode.DEDICATED);
            options.validateOutputs();
            options.validateInputs(scenarioPath, scenario.fixture(), fixture);
        } catch (IOException | IllegalArgumentException e) {
            System.err.println("Invalid run paths: " + e.getMessage());
            return 2;
        }
        Path artifactsDir = ArtifactWriter.scenarioArtifactsDir(options.artifactsDir(), scenario.name());
        long started = System.nanoTime();
        boolean dedicated = scenario.serverMode() == Scenario.ServerMode.DEDICATED;
        List<StepResult> steps = new ArrayList<>();
        ProfileManager.PreparedProfile profile = null;
        FixtureManager.PreparedFixture preparedFixture = null;
        Process clientProcess = null;
        Process serverProcess = null;
        BridgeClient client = null;
        BridgeClient server = null;
        StepFailure failure = null;
        int clientPort = -1;
        int serverPort = -1;
        int minecraftPort = -1;
        Map<String, Long> timings = new LinkedHashMap<>();
        long stageStart = System.nanoTime();
        try {
            ProfileManager.deleteRecursively(artifactsDir);
            Files.createDirectories(artifactsDir);
            if (dedicated && fixture == null) {
                throw new StepFailure("Dedicated server scenarios require a fixture", null, null, null)
                        .withContext(-1, "runner");
            }
            profile = ProfileManager.prepare(options.profileDir());
            timings.put("profilePrepareMs", elapsedMs(stageStart));
            if (fixture != null) {
                stageStart = System.nanoTime();
                try {
                    preparedFixture = FixtureManager.prepare(fixture, options, profile, scenario.serverMode());
                } catch (IOException e) {
                    throw new StepFailure("Fixture preparation failed: " + e.getMessage(), null, null, null)
                            .withContext(-1, "fixture");
                }
                timings.put("fixturePrepareMs", elapsedMs(stageStart));
            }
            clientPort = 0;
            serverPort = 0;
            String clientToken = BridgeSettings.generateToken();
            String serverToken = BridgeSettings.generateToken();
            if (dedicated) {
                stageStart = System.nanoTime();
                DedicatedServerManager.prepare(fixture, profile, 0);
                serverProcess = ProcessLauncher.startServer(options, profile, serverPort, serverToken,
                        DedicatedServerManager.bonusChest(fixture));
                server = new BridgeClient(profile.serverGameDir().resolve(Protocol.SERVER_DISCOVERY_FILE),
                        "server", serverPort, serverToken);
                Path serverLatestLog = profile.serverGameDir().resolve("logs/latest.log");
                server.waitReady(options.startupTimeoutMs(), serverProcess, serverLatestLog, profile.serverGradleLog());
                serverPort = server.port();
                minecraftPort = DedicatedServerManager.gamePort(server);
                timings.put("serverStartupMs", elapsedMs(stageStart));
                stageStart = System.nanoTime();
                clientProcess = ProcessLauncher.startClient(options, profile, clientPort, clientToken, serverPort, serverToken,
                        null, "127.0.0.1:" + minecraftPort);
                client = new BridgeClient(profile.clientGameDir().resolve(Protocol.CLIENT_DISCOVERY_FILE),
                        "client", clientPort, clientToken);
                client.waitReady(options.startupTimeoutMs(), clientProcess,
                        profile.clientGameDir().resolve("logs/latest.log"), profile.clientGradleLog());
                timings.put("clientStartupMs", elapsedMs(stageStart));
            } else {
                stageStart = System.nanoTime();
                clientProcess = ProcessLauncher.startClient(options, profile, clientPort, clientToken, serverPort, serverToken,
                        preparedFixture == null ? null : preparedFixture.quickPlayWorld(), null);
                client = new BridgeClient(profile.clientGameDir().resolve(Protocol.CLIENT_DISCOVERY_FILE),
                        "client", clientPort, clientToken);
                server = new BridgeClient(profile.clientGameDir().resolve(Protocol.SERVER_DISCOVERY_FILE),
                        "server", serverPort, serverToken);
                client.waitReady(options.startupTimeoutMs(), clientProcess,
                        profile.clientGameDir().resolve("logs/latest.log"), profile.clientGradleLog());
                timings.put("clientStartupMs", elapsedMs(stageStart));
            }
            if (fixture != null) {
                ProcessDiagnostics.phase("fixture");
                stageStart = System.nanoTime();
                try {
                    new FixtureSetup(client, server, profile, options, fixture, clientProcess, serverProcess, scenario.serverMode())
                            .setup(artifactsDir, timings);
                } catch (StepFailure stepFailure) {
                    throw stepFailure.stepIndex() >= 0 || stepFailure.action() != null
                            ? stepFailure
                            : stepFailure.withContext(-1, "fixture");
                } catch (RuntimeException e) {
                    throw new StepFailure("Fixture setup failed: " + e.getMessage(), null, null, null).withContext(-1, "fixture");
                }
                timings.put("fixtureSetupMs", elapsedMs(stageStart));
            }
            stageStart = System.nanoTime();
            StepExecutor executor = new StepExecutor(client, server, scenarioPath, profile, options.updateSnapshots(),
                    scenario.serverMode());
            for (int i = 0; i < scenario.steps().size(); i++) {
                ScenarioStep step = scenario.steps().get(i);
                long stepStart = System.nanoTime();
                try {
                    StepResult result = executor.execute(step, i);
                    steps.add(result);
                    System.out.println("[PASS] step " + i + " " + step.action() + " (" + result.durationMs() + " ms) " + result.message());
                } catch (StepFailure stepFailure) {
                    long durationMs = (System.nanoTime() - stepStart) / 1_000_000L;
                    StepFailure context = stepFailure.stepIndex() >= 0
                            ? stepFailure
                            : stepFailure.withContext(i, step.action());
                    steps.add(new StepResult(i, step.action(), false, durationMs, context.getMessage(), context.details()));
                    failure = context;
                    break;
                }
            }
            timings.put("scenarioStepsMs", elapsedMs(stageStart));
        } catch (StepFailure stepFailure) {
            failure = stepFailure.stepIndex() >= 0 || stepFailure.action() != null
                    ? stepFailure
                    : stepFailure.withContext(-1, "runner");
        } catch (BridgeClient.BridgeStartupException e) {
            failure = new StepFailure("Bridge startup failed: " + e.getMessage(), null, null, null).withContext(-1, "startup");
        } catch (Exception e) {
            failure = new StepFailure("Runner error: " + e.getMessage(), null, null, null).withContext(-1, "runner");
        }

        String diagnosticsSummary = null;
        Map<String, Object> diagnosticsMap = null;
        if (failure != null) {
            DiagnosticsCollector.Diagnostics diagnostics = DiagnosticsCollector.collect(
                    client, server, profile, dedicated, options.repoRoot());
            diagnosticsSummary = diagnostics.summary();
            diagnosticsMap = new LinkedHashMap<>(diagnostics.toMap());
            diagnosticsMap.put("error", failure.getMessage());
            diagnosticsMap.put("stepIndex", failure.stepIndex());
            diagnosticsMap.put("action", failure.action());
            try {
                DiagnosticsCollector.writeFailureArtifacts(artifactsDir, failure, diagnostics, client, profile, options.repoRoot());
            } catch (IOException e) {
                System.err.println("Could not write failure artifacts: " + e.getMessage());
            }
        }

        writeBridgeMetadata(artifactsDir, client, server, clientPort, serverPort, dedicated, minecraftPort);
        long shutdownStart = System.nanoTime();
        if (preparedFixture != null && server != null
                && (preparedFixture.existingSource() != null || preparedFixture.templateOutputDir() != null)) {
            try {
                server.postData("/save", new JsonObject(), 30_000L);
            } catch (RuntimeException e) {
                System.err.println("Could not flush world before termination: " + e.getMessage());
            }
        }
        ProcessDiagnostics.phase("shutdown");
        stopClient(client, clientProcess);
        if (dedicated) {
            DedicatedServerManager.stop(server, serverProcess);
        }
        if (failure == null) {
            try {
                ProcessDiagnostics.check();
            } catch (BridgeClient.BridgeStartupException e) {
                failure = new StepFailure(e.getMessage(), null, null, null).withContext(-1, "shutdown");
            }
        }
        if (preparedFixture != null) {
            try {
                FixtureManager.persistExisting(preparedFixture);
            } catch (IOException e) {
                if (failure == null) {
                    failure = new StepFailure("Could not persist existing world: " + e.getMessage(), null, null, null)
                            .withContext(-1, "fixture");
                } else {
                    System.err.println("Could not persist existing world: " + e.getMessage());
                }
            }
            if (failure == null && preparedFixture.templateOutputDir() != null) {
                try {
                    FixtureManager.saveTemplate(preparedFixture);
                } catch (IOException e) {
                    failure = new StepFailure("Could not save template: " + e.getMessage(), null, null, null)
                            .withContext(-1, "fixture");
                }
            }
        }
        timings.put("shutdownMs", elapsedMs(shutdownStart));
        if (failure != null) {
            DiagnosticsCollector.copyLogs(artifactsDir, profile, dedicated, options.repoRoot());
            deleteIfExists(failure.screenshotPath());
            deleteIfExists(failure.diffPath());
        }

        if (profile != null) {
            StartupMarkers.read(profile.clientGameDir().resolve("logs/latest.log"), timings);
            if (dedicated) {
                StartupMarkers.read(profile.serverGameDir().resolve("logs/latest.log"), timings);
            }
        }
        long durationMs = (System.nanoTime() - started) / 1_000_000L;
        timings.put("totalMs", durationMs);
        writeTimings(artifactsDir, timings, dedicated, options);
        int exitCode = failure == null ? 0 : 1;
        try {
            ArtifactWriter.writeResult(artifactsDir, scenario.name(), failure == null, exitCode, durationMs,
                    options.updateSnapshots(), steps, failure == null ? null : failure.getMessage(), diagnosticsMap,
                    options.repoRoot());
            ArtifactWriter.writeJUnitXml(artifactsDir, scenario.name(), failure == null, durationMs, steps,
                    failure == null ? null : failure.getMessage(), diagnosticsSummary, options.repoRoot());
        } catch (IOException e) {
            System.err.println("Could not write report: " + e.getMessage());
            return 1;
        }

        if (failure == null) {
            System.out.println("Scenario PASSED: " + scenario.name() + " in " + durationMs + " ms");
            System.out.println("Artifacts: " + artifactsDir);
            return 0;
        }
        System.err.println("Scenario FAILED: " + scenario.name());
        if (failure.stepIndex() >= 0) {
            System.err.println("Step " + failure.stepIndex() + " (" + failure.action() + "): " + failure.getMessage());
        } else {
            System.err.println(failure.getMessage());
        }
        if (diagnosticsSummary != null) {
            System.err.println(diagnosticsSummary);
        }
        System.err.println("Artifacts: " + artifactsDir);
        return 1;
    }

    static void writeTimings(Path artifactsDir, Map<String, Long> timings, boolean dedicated, RunnerOptions options) {
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("serverMode", dedicated ? "dedicated" : "integrated");
        report.put("launchMode", options.launchMode(dedicated));
        report.put("loader", options.loader().name().toLowerCase(java.util.Locale.ROOT));
        report.putAll(timings);
        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        try {
            Files.writeString(artifactsDir.resolve("timings.json"), gson.toJson(report) + System.lineSeparator(),
                    StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("Could not write timings: " + e.getMessage());
        }
    }

    static long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000L;
    }

    static void stopClient(BridgeClient client, Process process) {
        if (process != null && !process.isAlive()) {
            return;
        }
        boolean requested = false;
        if (client != null) {
            try {
                client.postData("/quit", new JsonObject(), 10_000L);
                requested = true;
            } catch (RuntimeException e) {
                System.err.println("Could not request client shutdown: " + e.getMessage());
            }
        }
        if (process == null) {
            return;
        }
        if (ProcessLauncher.awaitExit(process, requested ? 30_000L : 5_000L)) {
            return;
        }
        ProcessLauncher.terminate(process);
    }

    static void writeBridgeMetadata(
            Path artifactsDir,
            BridgeClient client,
            BridgeClient server,
            int clientPort,
            int serverPort,
            boolean dedicated,
            int minecraftPort
    ) {
        Map<String, Object> bridge = new LinkedHashMap<>();
        bridge.put("serverMode", dedicated ? "dedicated" : "integrated");
        bridge.put("clientPort", client == null ? clientPort : client.port());
        bridge.put("serverPort", server == null ? serverPort : server.port());
        if (dedicated) {
            bridge.put("minecraftServerPort", minecraftPort);
        }
        bridge.put("clientDiscoveryMatchedExpected", client != null && client.discoveryMatchesExpected());
        bridge.put("serverDiscoveryMatchedExpected", server != null && server.discoveryMatchesExpected());
        bridge.put("token", "<redacted>");
        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        try {
            Files.writeString(artifactsDir.resolve("bridge.json"), gson.toJson(bridge) + System.lineSeparator(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("Could not write bridge metadata: " + e.getMessage());
        }
    }

    static void deleteIfExists(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
        }
    }
}
