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

public final class SuiteRunner {
    private final RunnerOptions options;

    public SuiteRunner(RunnerOptions options) {
        this.options = options;
    }

    public int run(SuiteDefinition suite) {
        long suiteStarted = System.nanoTime();
        Path artifactsDir = options.artifactsDir();
        boolean dedicated = suite.serverMode() == Scenario.ServerMode.DEDICATED;
        Map<String, Long> timings = new LinkedHashMap<>();
        List<Map<String, Object>> scenarioSummaries = new ArrayList<>();
        ProfileManager.PreparedProfile profile = null;
        FixtureManager.PreparedFixture preparedFixture = null;
        Process clientProcess = null;
        Process serverProcess = null;
        BridgeClient client = null;
        BridgeClient server = null;
        StepFailure suiteFailure = null;
        int clientPort = -1;
        int serverPort = -1;
        int minecraftPort = -1;
        long stageStart = System.nanoTime();
        try {
            Files.createDirectories(artifactsDir);
            profile = ProfileManager.prepare(options.profileDir());
            timings.put("profilePrepareMs", ScenarioRunner.elapsedMs(stageStart));
            if (suite.fixture() != null) {
                stageStart = System.nanoTime();
                try {
                    preparedFixture = FixtureManager.prepare(suite.fixture(), options, profile, suite.serverMode());
                } catch (IOException e) {
                    throw new StepFailure("Fixture preparation failed: " + e.getMessage(), null, null, null)
                            .withContext(-1, "fixture");
                }
                timings.put("fixturePrepareMs", ScenarioRunner.elapsedMs(stageStart));
            }
            clientPort = Ports.freeLoopbackPort();
            serverPort = Ports.freeLoopbackPort();
            while (serverPort == clientPort) {
                serverPort = Ports.freeLoopbackPort();
            }
            if (dedicated) {
                minecraftPort = Ports.freeLoopbackPort();
                while (minecraftPort == clientPort || minecraftPort == serverPort) {
                    minecraftPort = Ports.freeLoopbackPort();
                }
            }
            String clientToken = BridgeSettings.generateToken();
            String serverToken = BridgeSettings.generateToken();
            if (dedicated) {
                stageStart = System.nanoTime();
                DedicatedServerManager.prepare(suite.fixture(), profile, minecraftPort);
                serverProcess = ProcessLauncher.startServer(options, profile, serverPort, serverToken,
                        DedicatedServerManager.bonusChest(suite.fixture()));
                server = new BridgeClient(profile.serverGameDir().resolve(Protocol.SERVER_DISCOVERY_FILE),
                        "server", serverPort, serverToken);
                Path serverLatestLog = profile.serverGameDir().resolve("logs/latest.log");
                server.waitReady(options.startupTimeoutMs(), serverProcess, serverLatestLog, profile.serverGradleLog());
                timings.put("serverStartupMs", ScenarioRunner.elapsedMs(stageStart));
                stageStart = System.nanoTime();
                clientProcess = ProcessLauncher.startClient(options, profile, clientPort, clientToken, serverPort, serverToken,
                        null, "127.0.0.1:" + minecraftPort);
                client = new BridgeClient(profile.clientGameDir().resolve(Protocol.CLIENT_DISCOVERY_FILE),
                        "client", clientPort, clientToken);
                client.waitReady(options.startupTimeoutMs(), clientProcess,
                        profile.clientGameDir().resolve("logs/latest.log"), profile.clientGradleLog());
                timings.put("clientStartupMs", ScenarioRunner.elapsedMs(stageStart));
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
                timings.put("clientStartupMs", ScenarioRunner.elapsedMs(stageStart));
            }
            if (suite.fixture() != null) {
                stageStart = System.nanoTime();
                try {
                    new FixtureSetup(client, server, profile, options, suite.fixture(), clientProcess, serverProcess, suite.serverMode())
                            .setup(artifactsDir, timings);
                } catch (StepFailure stepFailure) {
                    throw stepFailure.stepIndex() >= 0 || stepFailure.action() != null
                            ? stepFailure
                            : stepFailure.withContext(-1, "fixture");
                } catch (RuntimeException e) {
                    throw new StepFailure("Fixture setup failed: " + e.getMessage(), null, null, null)
                            .withContext(-1, "fixture");
                }
                timings.put("fixtureSetupMs", ScenarioRunner.elapsedMs(stageStart));
            }
        } catch (StepFailure stepFailure) {
            suiteFailure = stepFailure.stepIndex() >= 0 || stepFailure.action() != null
                    ? stepFailure
                    : stepFailure.withContext(-1, "suite");
        } catch (BridgeClient.BridgeStartupException e) {
            suiteFailure = new StepFailure("Bridge startup failed: " + e.getMessage(), null, null, null)
                    .withContext(-1, "startup");
        } catch (Exception e) {
            suiteFailure = new StepFailure("Suite setup failed: " + e.getMessage(), null, null, null)
                    .withContext(-1, "suite");
        }

        if (suiteFailure == null) {
            boolean abort = false;
            for (SuiteDefinition.Entry entry : suite.entries()) {
                if (abort) {
                    scenarioSummaries.add(skippedSummary(entry, "skipped after previous failure"));
                    continue;
                }
                Map<String, Object> summary = runScenario(entry, suite, artifactsDir, profile, client, server,
                        clientPort, serverPort, dedicated, minecraftPort);
                scenarioSummaries.add(summary);
                if (!Boolean.TRUE.equals(summary.get("success")) && !options.continueOnFailure()) {
                    abort = true;
                }
            }
        } else {
            for (SuiteDefinition.Entry entry : suite.entries()) {
                scenarioSummaries.add(notRunSummary(entry, suiteFailure.getMessage()));
            }
        }

        if (suiteFailure != null) {
            writeSuiteFailureDiagnostics(artifactsDir, suiteFailure, client, server, profile, dedicated);
        }
        ScenarioRunner.writeBridgeMetadata(artifactsDir, client, server, clientPort, serverPort, dedicated, minecraftPort);
        long shutdownStart = System.nanoTime();
        if (preparedFixture != null && server != null
                && (preparedFixture.existingSource() != null || preparedFixture.templateOutputDir() != null)) {
            try {
                server.postData("/save", new JsonObject(), 30_000L);
            } catch (RuntimeException e) {
                System.err.println("Could not flush world before termination: " + e.getMessage());
            }
        }
        ScenarioRunner.stopClient(client, clientProcess);
        if (dedicated) {
            DedicatedServerManager.stop(server, serverProcess);
        }
        if (preparedFixture != null) {
            try {
                FixtureManager.persistExisting(preparedFixture);
            } catch (IOException e) {
                if (suiteFailure == null) {
                    suiteFailure = new StepFailure("Could not persist existing world: " + e.getMessage(), null, null, null)
                            .withContext(-1, "fixture");
                } else {
                    System.err.println("Could not persist existing world: " + e.getMessage());
                }
            }
        }
        timings.put("shutdownMs", ScenarioRunner.elapsedMs(shutdownStart));
        if (profile != null) {
            StartupMarkers.read(profile.clientGameDir().resolve("logs/latest.log"), timings);
            if (dedicated) {
                StartupMarkers.read(profile.serverGameDir().resolve("logs/latest.log"), timings);
            }
        }
        if (suiteFailure != null && profile != null) {
            DiagnosticsCollector.copyLogs(artifactsDir, profile, dedicated, options.repoRoot());
        }
        long suiteDurationMs = ScenarioRunner.elapsedMs(suiteStarted);
        timings.put("totalMs", suiteDurationMs);
        boolean anyFailure = suiteFailure != null
                || scenarioSummaries.stream().anyMatch(summary -> !Boolean.TRUE.equals(summary.get("success")));
        writeSuiteReport(artifactsDir, suite, dedicated, suiteFailure, timings, scenarioSummaries, anyFailure, suiteDurationMs);
        if (anyFailure) {
            System.err.println("Suite FAILED: " + suite.name() + " in " + suiteDurationMs + " ms");
            if (suiteFailure != null) {
                System.err.println(suiteFailure.getMessage());
            }
            System.err.println("Artifacts: " + artifactsDir);
            return 1;
        }
        System.out.println("Suite PASSED: " + suite.name() + " in " + suiteDurationMs + " ms");
        System.out.println("Artifacts: " + artifactsDir);
        return 0;
    }

    private Map<String, Object> runScenario(
            SuiteDefinition.Entry entry,
            SuiteDefinition suite,
            Path suiteArtifactsDir,
            ProfileManager.PreparedProfile profile,
            BridgeClient client,
            BridgeClient server,
            int clientPort,
            int serverPort,
            boolean dedicated,
            int minecraftPort
    ) {
        Scenario scenario = entry.scenario();
        Path artifactsDir = ArtifactWriter.scenarioArtifactsDir(suiteArtifactsDir, scenario.name());
        long started = System.nanoTime();
        List<StepResult> steps = new ArrayList<>();
        StepFailure failure = null;
        Map<String, Object> diagnosticsMap = null;
        String diagnosticsSummary = null;
        try {
            ProfileManager.deleteRecursively(artifactsDir);
            Files.createDirectories(artifactsDir);
        } catch (IOException e) {
            failure = new StepFailure("Could not prepare scenario artifacts: " + e.getMessage(), null, null, null)
                    .withContext(-1, "runner");
        }
        long stepsStart = System.nanoTime();
        if (failure == null) {
            try {
                StepExecutor executor = new StepExecutor(client, server, entry.path(), profile, options.updateSnapshots(), suite.serverMode());
                for (int i = 0; i < scenario.steps().size(); i++) {
                    ScenarioStep step = scenario.steps().get(i);
                    long stepStart = System.nanoTime();
                    try {
                        StepResult result = executor.execute(step, i);
                        steps.add(result);
                        System.out.println("[PASS] " + scenario.name() + " step " + i + " " + step.action() + " (" + result.durationMs() + " ms) " + result.message());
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
            } catch (Exception e) {
                failure = new StepFailure("Runner error: " + e.getMessage(), null, null, null)
                        .withContext(-1, "runner");
            }
        }
        long scenarioStepsMs = ScenarioRunner.elapsedMs(stepsStart);
        long scenarioDurationMs = ScenarioRunner.elapsedMs(started);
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
            DiagnosticsCollector.copyLogs(artifactsDir, profile, dedicated, options.repoRoot());
        }
        ScenarioRunner.writeBridgeMetadata(artifactsDir, client, server, clientPort, serverPort, dedicated, minecraftPort);
        Map<String, Long> scenarioTimings = new LinkedHashMap<>();
        scenarioTimings.put("scenarioStepsMs", scenarioStepsMs);
        scenarioTimings.put("scenarioDurationMs", scenarioDurationMs);
        ScenarioRunner.writeTimings(artifactsDir, scenarioTimings, dedicated);
        int exitCode = failure == null ? 0 : 1;
        try {
            ArtifactWriter.writeResult(artifactsDir, scenario.name(), failure == null, exitCode, scenarioDurationMs,
                    options.updateSnapshots(), steps, failure == null ? null : failure.getMessage(), diagnosticsMap,
                    options.repoRoot());
            ArtifactWriter.writeJUnitXml(artifactsDir, scenario.name(), failure == null, scenarioDurationMs, steps,
                    failure == null ? null : failure.getMessage(), diagnosticsSummary, options.repoRoot());
        } catch (IOException e) {
            System.err.println("Could not write report for " + scenario.name() + ": " + e.getMessage());
            if (failure == null) {
                failure = new StepFailure("Could not write report: " + e.getMessage(), null, null, null)
                        .withContext(-1, "runner");
            }
        }
        if (failure != null) {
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
        } else {
            System.out.println("Scenario PASSED: " + scenario.name() + " in " + scenarioDurationMs + " ms");
            System.out.println("Artifacts: " + artifactsDir);
        }
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("name", scenario.name());
        summary.put("path", relative(entry.path()));
        summary.put("status", failure == null ? "passed" : "failed");
        summary.put("success", failure == null);
        summary.put("durationMs", scenarioDurationMs);
        summary.put("stepsMs", scenarioStepsMs);
        summary.put("artifacts", relative(artifactsDir));
        summary.put("error", failure == null ? null : failure.getMessage());
        return summary;
    }

    private Map<String, Object> skippedSummary(SuiteDefinition.Entry entry, String reason) {
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("name", entry.scenario().name());
        summary.put("path", relative(entry.path()));
        summary.put("status", "skipped");
        summary.put("success", false);
        summary.put("durationMs", 0L);
        summary.put("stepsMs", 0L);
        summary.put("artifacts", null);
        summary.put("error", reason);
        return summary;
    }

    private Map<String, Object> notRunSummary(SuiteDefinition.Entry entry, String reason) {
        Map<String, Object> summary = skippedSummary(entry, reason);
        summary.put("status", "not-run");
        return summary;
    }

    private void writeSuiteFailureDiagnostics(
            Path artifactsDir,
            StepFailure failure,
            BridgeClient client,
            BridgeClient server,
            ProfileManager.PreparedProfile profile,
            boolean dedicated
    ) {
        if (profile == null) {
            return;
        }
        DiagnosticsCollector.Diagnostics diagnostics = DiagnosticsCollector.collect(
                client, server, profile, dedicated, options.repoRoot());
        try {
            DiagnosticsCollector.writeFailureArtifacts(artifactsDir, failure, diagnostics, client, profile, options.repoRoot());
        } catch (IOException e) {
            System.err.println("Could not write suite failure artifacts: " + e.getMessage());
        }
    }

    private void writeSuiteReport(
            Path artifactsDir,
            SuiteDefinition suite,
            boolean dedicated,
            StepFailure suiteFailure,
            Map<String, Long> timings,
            List<Map<String, Object>> scenarioSummaries,
            boolean anyFailure,
            long suiteDurationMs
    ) {
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("name", suite.name());
        report.put("serverMode", dedicated ? "dedicated" : "integrated");
        report.put("headless", options.headless());
        report.put("continueOnFailure", options.continueOnFailure());
        report.put("success", !anyFailure);
        report.put("error", suiteFailure == null ? null : suiteFailure.getMessage());
        report.put("fixture", suite.fixturePath() == null ? null : relative(suite.fixturePath()));
        report.put("scenarios", scenarioSummaries);
        report.put("timings", timings);
        report.put("totalMs", suiteDurationMs);
        Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
        try {
            Files.writeString(artifactsDir.resolve("suite.json"), gson.toJson(report) + System.lineSeparator(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("Could not write suite report: " + e.getMessage());
        }
    }

    private String relative(Path path) {
        if (path == null) {
            return null;
        }
        Path absolute = path.toAbsolutePath().normalize();
        try {
            return options.repoRoot().relativize(absolute).toString().replace('\\', '/');
        } catch (IllegalArgumentException e) {
            return absolute.getFileName().toString();
        }
    }
}
