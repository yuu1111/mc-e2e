package dev.mce2e.runner;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import dev.mce2e.protocol.BridgeSettings;
import dev.mce2e.protocol.Protocol;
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
        Path artifactsDir = ArtifactWriter.scenarioArtifactsDir(options.artifactsDir(), scenario.name());
        long started = System.nanoTime();
        List<StepResult> steps = new ArrayList<>();
        ProfileManager.PreparedProfile profile = null;
        FixtureManager.PreparedFixture preparedFixture = null;
        Process process = null;
        BridgeClient client = null;
        BridgeClient server = null;
        StepFailure failure = null;
        int clientPort = -1;
        int serverPort = -1;
        try {
            ProfileManager.deleteRecursively(artifactsDir);
            Files.createDirectories(artifactsDir);
            profile = ProfileManager.prepare(options.profileDir());
            if (fixture != null) {
                try {
                    preparedFixture = FixtureManager.prepare(fixture, options, profile);
                } catch (IOException e) {
                    throw new StepFailure("Fixture preparation failed: " + e.getMessage(), null, null, null)
                            .withContext(-1, "fixture");
                }
            }
            clientPort = Ports.freeLoopbackPort();
            serverPort = Ports.freeLoopbackPort();
            while (serverPort == clientPort) {
                serverPort = Ports.freeLoopbackPort();
            }
            String clientToken = BridgeSettings.generateToken();
            String serverToken = BridgeSettings.generateToken();
            process = ProcessLauncher.startClient(options, profile, clientPort, clientToken, serverPort, serverToken,
                    preparedFixture == null ? null : preparedFixture.quickPlayWorld());
            client = new BridgeClient(profile.clientGameDir().resolve(Protocol.CLIENT_DISCOVERY_FILE),
                    "client", clientPort, clientToken);
            server = new BridgeClient(profile.clientGameDir().resolve(Protocol.SERVER_DISCOVERY_FILE),
                    "server", serverPort, serverToken);
            Path latestLog = profile.clientGameDir().resolve("logs/latest.log");
            client.waitReady(options.startupTimeoutMs(), process, latestLog, profile.clientGradleLog());
            if (fixture != null) {
                try {
                    new FixtureSetup(client, server, profile, options, fixture, process).setup(artifactsDir);
                } catch (StepFailure stepFailure) {
                    throw stepFailure.stepIndex() >= 0 || stepFailure.action() != null
                            ? stepFailure
                            : stepFailure.withContext(-1, "fixture");
                } catch (RuntimeException e) {
                    throw new StepFailure("Fixture setup failed: " + e.getMessage(), null, null, null).withContext(-1, "fixture");
                }
            }
            StepExecutor executor = new StepExecutor(client, server, scenarioPath, profile, options.updateSnapshots());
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
            DiagnosticsCollector.Diagnostics diagnostics = DiagnosticsCollector.collect(client, server, profile);
            diagnosticsSummary = diagnostics.summary();
            diagnosticsMap = new LinkedHashMap<>(diagnostics.toMap());
            diagnosticsMap.put("error", failure.getMessage());
            diagnosticsMap.put("stepIndex", failure.stepIndex());
            diagnosticsMap.put("action", failure.action());
            try {
                DiagnosticsCollector.writeFailureArtifacts(artifactsDir, failure, diagnostics, client, profile);
            } catch (IOException e) {
                System.err.println("Could not write failure artifacts: " + e.getMessage());
            }
        }

        writeBridgeMetadata(artifactsDir, client, server, clientPort, serverPort);
        if (preparedFixture != null && server != null
                && (preparedFixture.existingSource() != null || preparedFixture.templateOutputDir() != null)) {
            try {
                server.postData("/save", new JsonObject(), 30_000L);
            } catch (RuntimeException e) {
                System.err.println("Could not flush world before termination: " + e.getMessage());
            }
        }
        ProcessLauncher.terminate(process);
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
        if (failure != null) {
            DiagnosticsCollector.copyLogs(artifactsDir, profile);
            deleteIfExists(failure.screenshotPath());
            deleteIfExists(failure.diffPath());
        }

        long durationMs = (System.nanoTime() - started) / 1_000_000L;
        int exitCode = failure == null ? 0 : 1;
        try {
            ArtifactWriter.writeResult(artifactsDir, scenario.name(), failure == null, exitCode, durationMs,
                    options.updateSnapshots(), steps, failure == null ? null : failure.getMessage(), diagnosticsMap);
            ArtifactWriter.writeJUnitXml(artifactsDir, scenario.name(), failure == null, durationMs, steps,
                    failure == null ? null : failure.getMessage(), diagnosticsSummary);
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

    private static void writeBridgeMetadata(Path artifactsDir, BridgeClient client, BridgeClient server, int clientPort, int serverPort) {
        Map<String, Object> bridge = new LinkedHashMap<>();
        bridge.put("clientPort", clientPort);
        bridge.put("serverPort", serverPort);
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

    private static void deleteIfExists(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
        }
    }
}
