package dev.mce2e.runner.scenario;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.http.BridgeSettings;
import dev.mce2e.runner.execution.StepExecutor;
import dev.mce2e.runner.execution.StepFailure;
import dev.mce2e.runner.execution.StepResult;
import dev.mce2e.runner.fixture.DedicatedServerManager;
import dev.mce2e.runner.fixture.FixtureManager;
import dev.mce2e.runner.fixture.FixtureSetup;
import dev.mce2e.runner.report.ArtifactWriter;
import dev.mce2e.runner.report.DiagnosticsCollector;
import dev.mce2e.runner.report.ReportSanitizer;
import dev.mce2e.runner.runtime.BridgeClient;
import dev.mce2e.runner.runtime.ProcessDiagnostics;
import dev.mce2e.runner.runtime.ProcessLauncher;
import dev.mce2e.runner.runtime.ProfileManager;
import dev.mce2e.runner.runtime.RunnerOptions;
import dev.mce2e.runner.runtime.StartupMarkers;
import dev.mce2e.runner.scenario.SuiteDefinition.Entry;
import dev.mce2e.runner.scenario.SuiteDefinition.Group;
import dev.mce2e.scenario.Scenario;
import dev.mce2e.scenario.step.ScenarioStep;
import java.io.IOException;
import java.io.PrintStream;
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

    private record GroupResult(Map<String, Long> timings, List<Map<String, Object>> scenarios,
                               String error, boolean unsafeToRestart) {
        boolean passed() {
            return error == null && scenarios.stream().allMatch(s -> Boolean.TRUE.equals(s.get("success")));
        }
    }

    public int run(SuiteDefinition suite) {
        try {
            options.requireServerMode(suite.groups().stream().anyMatch(group -> group.serverMode() == Scenario.ServerMode.DEDICATED));
            options.validateOutputs();
            for (Group group : suite.groups()) {
                for (Entry entry : group.entries()) {
                    options.validateInputs(entry.path(), entry.scenario().fixture(), group.fixture());
                }
            }
        } catch (IOException | IllegalArgumentException e) {
            System.err.println("Invalid suite paths: " + e.getMessage());
            return 2;
        }
        long started = System.nanoTime();
        boolean mixed = suite.groups().size() > 1;
        List<Map<String, Object>> groups = new ArrayList<>();
        List<Map<String, Object>> scenarios = new ArrayList<>();
        Map<String, Long> timings = new LinkedHashMap<>();
        boolean success = true;
        boolean abort = false;
        String error = null;
        for (SuiteDefinition.Group group : suite.groups()) {
            int index = groups.size() + 1;
            Path suffix = mixed ? Path.of("groups", Integer.toString(index)) : Path.of("");
            Path profile = options.profileDir().resolve(suffix);
            Path artifacts = options.artifactsDir().resolve(suffix);
            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("index", index);
            metadata.put("serverMode", mode(group));
            metadata.put("launchMode", options.launchMode(group.serverMode() == Scenario.ServerMode.DEDICATED));
            metadata.put("fixture", relative(group.fixturePath()));
            groups.add(metadata);
            if (abort) {
                metadata.put("status", "skipped");
                for (SuiteDefinition.Entry entry : group.entries()) {
                    scenarios.add(skippedSummary(entry, "skipped after previous failure"));
                }
            } else {
                GroupResult result = ProcessDiagnostics.monitor(() -> runGroup(group, profile, artifacts));
                scenarios.addAll(result.scenarios());
                metadata.put("artifacts", relative(artifacts));
                metadata.put("profile", relative(profile));
                metadata.put("status", result.passed() ? "passed" : "failed");
                metadata.put("error", result.error());
                metadata.put("timings", result.timings());
                if (!mixed) {
                    timings.putAll(result.timings());
                }
                if (!result.passed()) {
                    success = false;
                    abort = result.unsafeToRestart() || !options.continueOnFailure();
                    if (error == null) {
                        error = result.error();
                    }
                }
            }
            for (int i = scenarios.size() - group.entries().size(); i < scenarios.size(); i++) {
                scenarios.get(i).put("group", index);
            }
        }
        long totalMs = ScenarioRunner.elapsedMs(started);
        timings.put("totalMs", totalMs);
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("name", suite.name());
        SuiteDefinition.Group first = suite.groups().getFirst();
        report.put("serverMode", suite.groups().stream().allMatch(g -> g.serverMode() == first.serverMode())
                ? mode(first) : "mixed");
        report.put("headless", options.headless());
        report.put("launchMode", options.launchMode());
        report.put("loader", options.loader().name().toLowerCase(java.util.Locale.ROOT));
        report.put("continueOnFailure", options.continueOnFailure());
        report.put("success", success);
        report.put("error", error);
        report.put("fixture", mixed ? null : relative(first.fixturePath()));
        report.put("groups", groups);
        report.put("scenarios", scenarios);
        report.put("timings", timings);
        report.put("totalMs", totalMs);
        Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
        try {
            String json = gson.toJson(ReportSanitizer.sanitizeObject(report, options.repoRoot()));
            Files.writeString(options.artifactsDir().resolve("suite.json"), json + System.lineSeparator(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("Could not write suite report: " + e.getMessage());
            return 1;
        }
        PrintStream output = success ? System.out : System.err;
        output.println((success ? "Suite PASSED: " : "Suite FAILED: ") + suite.name() + " in " + totalMs + " ms");
        output.println("Artifacts: " + options.artifactsDir());
        return success ? 0 : 1;
    }

    private static String mode(SuiteDefinition.Group group) {
        return group.serverMode() == Scenario.ServerMode.DEDICATED ? "dedicated" : "integrated";
    }

    private GroupResult runGroup(SuiteDefinition.Group group, Path profileDir, Path artifactsDir) {
        long groupStarted = System.nanoTime();
        boolean unsafeToRestart = false;
        boolean dedicated = group.serverMode() == Scenario.ServerMode.DEDICATED;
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
            profile = ProfileManager.prepare(profileDir);
            timings.put("profilePrepareMs", ScenarioRunner.elapsedMs(stageStart));
            if (group.fixture() != null) {
                stageStart = System.nanoTime();
                try {
                    preparedFixture = FixtureManager.prepare(group.fixture(), options, profile, group.serverMode());
                } catch (IOException e) {
                    throw new StepFailure("Fixture preparation failed: " + e.getMessage(), null, null, null)
                            .withContext(-1, "fixture");
                }
                timings.put("fixturePrepareMs", ScenarioRunner.elapsedMs(stageStart));
            }
            clientPort = 0;
            serverPort = 0;
            String clientToken = BridgeSettings.generateToken();
            String serverToken = BridgeSettings.generateToken();
            if (dedicated) {
                stageStart = System.nanoTime();
                DedicatedServerManager.prepare(group.fixture(), profile, 0);
                serverProcess = ProcessLauncher.startServer(options, profile, serverPort, serverToken,
                        DedicatedServerManager.bonusChest(group.fixture()));
                server = new BridgeClient(profile.serverGameDir().resolve(Protocol.SERVER_DISCOVERY_FILE),
                        "server", serverPort, serverToken);
                Path serverLatestLog = profile.serverGameDir().resolve("logs/latest.log");
                server.waitReady(options.startupTimeoutMs(), serverProcess, serverLatestLog, profile.serverGradleLog());
                serverPort = server.port();
                minecraftPort = DedicatedServerManager.gamePort(server);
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
            if (group.fixture() != null) {
                ProcessDiagnostics.phase("fixture");
                stageStart = System.nanoTime();
                try {
                    new FixtureSetup(client, server, profile, options, group.fixture(), clientProcess, serverProcess, group.serverMode())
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

        long shutdownStart;
        try {
            if (suiteFailure == null) {
                boolean abort = false;
                for (SuiteDefinition.Entry entry : group.entries()) {
                    if (abort) {
                        scenarioSummaries.add(skippedSummary(entry, "skipped after previous failure"));
                        continue;
                    }
                    Map<String, Object> summary = runScenario(entry, group, artifactsDir, profile, client, server,
                            clientPort, serverPort, dedicated, minecraftPort);
                    scenarioSummaries.add(summary);
                    if (!Boolean.TRUE.equals(summary.get("success")) && !options.continueOnFailure()) {
                        abort = true;
                    }
                }
            } else {
                for (SuiteDefinition.Entry entry : group.entries()) {
                    scenarioSummaries.add(notRunSummary(entry, suiteFailure.getMessage()));
                }
            }

            if (suiteFailure != null) {
                writeSuiteFailureDiagnostics(artifactsDir, suiteFailure, client, server, profile, dedicated);
            }
            ArtifactWriter.writeBridgeMetadata(artifactsDir, client, server, clientPort, serverPort, dedicated, minecraftPort);
        } catch (RuntimeException e) {
            suiteFailure = new StepFailure("Group execution failed: " + e.getMessage(), null, null, null);
            for (int i = scenarioSummaries.size(); i < group.entries().size(); i++) {
                scenarioSummaries.add(notRunSummary(group.entries().get(i), suiteFailure.getMessage()));
            }
        } finally {
            shutdownStart = System.nanoTime();
            if (preparedFixture != null && preparedFixture.existingSource() != null && server != null && suiteFailure == null) {
                try {
                    server.postData("/save", new JsonObject(), 30_000L);
                } catch (RuntimeException e) {
                    suiteFailure = new StepFailure("Could not flush world: " + e.getMessage(), null, null, null);
                }
            }
            ProcessDiagnostics.phase("shutdown");
            try {
                ProcessLauncher.stopClient(client, clientProcess);
            } finally {
                if (dedicated) {
                    DedicatedServerManager.stop(server, serverProcess);
                }
            }
        }
        if (suiteFailure == null) {
            try {
                ProcessDiagnostics.check();
            } catch (BridgeClient.BridgeStartupException e) {
                suiteFailure = new StepFailure(e.getMessage(), null, null, null);
            }
        }
        if ((clientProcess != null && clientProcess.isAlive()) || (serverProcess != null && serverProcess.isAlive())
                || Thread.currentThread().isInterrupted()) {
            suiteFailure = new StepFailure("Group shutdown incomplete; refusing to restart", null, null, null);
            unsafeToRestart = true;
        } else if (preparedFixture != null && suiteFailure == null) {
            try {
                FixtureManager.persistExisting(preparedFixture);
            } catch (IOException e) {
                suiteFailure = new StepFailure("Could not persist existing world: " + e.getMessage(), null, null, null);
                unsafeToRestart = true;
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
        timings.put("totalMs", ScenarioRunner.elapsedMs(groupStarted));
        if (suiteFailure != null) {
            System.err.println(ReportSanitizer.sanitize(suiteFailure.getMessage(), options.repoRoot()));
        }
        return new GroupResult(timings, scenarioSummaries, suiteFailure == null ? null : suiteFailure.getMessage(),
                unsafeToRestart);
    }

    private Map<String, Object> runScenario(
            SuiteDefinition.Entry entry,
            SuiteDefinition.Group group,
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
                StepExecutor executor = new StepExecutor(client, server, entry.path(), profile, options.updateSnapshots(), group.serverMode());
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
        ArtifactWriter.writeBridgeMetadata(artifactsDir, client, server, clientPort, serverPort, dedicated, minecraftPort);
        Map<String, Long> scenarioTimings = new LinkedHashMap<>();
        scenarioTimings.put("scenarioStepsMs", scenarioStepsMs);
        scenarioTimings.put("scenarioDurationMs", scenarioDurationMs);
        ArtifactWriter.writeTimings(artifactsDir, scenarioTimings, dedicated, options);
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
