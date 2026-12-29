package dev.mce2e.runner.report;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.runner.execution.StepFailure;
import dev.mce2e.runner.runtime.BridgeClient;
import dev.mce2e.runner.runtime.ProfileManager;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public final class DiagnosticsCollector {
    private static final Gson GSON = new Gson();
    private static final Gson PRETTY = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final int LOG_TAIL_LINES = 40;

    private DiagnosticsCollector() {}

    public record Diagnostics(
            String currentScreen,
            JsonObject clientState,
            JsonObject serverState,
            JsonObject screenTree,
            JsonObject clientLogs,
            JsonObject events,
            String recentClientLog,
            String recentClientGradleLog,
            String recentServerLog,
            String recentServerGradleLog
    ) {
        public String summary() {
            StringBuilder summary = new StringBuilder();
            summary.append("Current screen: ").append(currentScreen == null ? "(unknown)" : currentScreen).append('\n');
            summary.append("Client state: ").append(clientState == null ? "(unavailable)" : GSON.toJson(clientState)).append('\n');
            if (serverState != null) {
                summary.append("Server state: ").append(GSON.toJson(serverState)).append('\n');
            }
            if (recentClientLog != null && !recentClientLog.isBlank()) {
                summary.append("Recent client log:\n").append(recentClientLog).append('\n');
            }
            if (recentServerLog != null && !recentServerLog.isBlank()) {
                summary.append("Recent server log:\n").append(recentServerLog).append('\n');
            }
            return summary.toString();
        }

        public Map<String, Object> toMap() {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("currentScreen", currentScreen);
            map.put("clientState", clientState);
            map.put("serverState", serverState);
            map.put("clientLogs", clientLogs);
            map.put("events", events);
            map.put("recentClientLog", recentClientLog);
            map.put("recentClientGradleLog", recentClientGradleLog);
            map.put("recentServerLog", recentServerLog);
            map.put("recentServerGradleLog", recentServerGradleLog);
            return map;
        }
    }

    public static Diagnostics collect(
            BridgeClient client,
            BridgeClient server,
            ProfileManager.PreparedProfile profile,
            boolean dedicated,
            Path repoRoot
    ) {
        JsonObject clientState = null;
        JsonObject screenTree = null;
        JsonObject serverState = null;
        JsonObject clientLogs = null;
        if (client != null) {
            try {
                clientState = client.getState();
            } catch (Exception ignored) {
            }
            try {
                screenTree = client.getScreen();
            } catch (Exception ignored) {
            }
            try {
                JsonObject request = new JsonObject();
                request.addProperty("action", "logs");
                request.addProperty("level", "WARN");
                request.addProperty("limit", LOG_TAIL_LINES);
                clientLogs = client.postData("/logs", request, 2_000);
            } catch (Exception ignored) {
            }
        }
        if (server != null && profile != null) {
            try {
                serverState = server.getState();
            } catch (Exception ignored) {
            }
        }
        String currentScreen = null;
        if (clientState != null && clientState.has("screen") && !clientState.get("screen").isJsonNull()) {
            currentScreen = clientState.get("screen").getAsString();
        } else if (screenTree != null && screenTree.has("screen") && !screenTree.get("screen").isJsonNull()) {
            currentScreen = screenTree.get("screen").getAsString();
        } else if (clientState != null) {
            currentScreen = "(none)";
        }
        String latestLog = null;
        String gradleLog = null;
        String serverLog = null;
        String serverGradleLog = null;
        if (profile != null) {
            latestLog = ReportSanitizer.sanitize(
                    BridgeClient.tail(profile.clientGameDir().resolve("logs/latest.log"), LOG_TAIL_LINES), repoRoot);
            gradleLog = ReportSanitizer.sanitize(BridgeClient.tail(profile.clientGradleLog(), LOG_TAIL_LINES), repoRoot);
            if (dedicated) {
                serverLog = ReportSanitizer.sanitize(
                        BridgeClient.tail(profile.serverGameDir().resolve("logs/latest.log"), LOG_TAIL_LINES), repoRoot);
                serverGradleLog = ReportSanitizer.sanitize(BridgeClient.tail(profile.serverGradleLog(), LOG_TAIL_LINES), repoRoot);
            }
        }
        JsonObject events = new JsonObject();
        recent(events, "client", client);
        recent(events, "server", server);
        return new Diagnostics(currentScreen, clientState, serverState, screenTree, clientLogs, events,
                latestLog, gradleLog, serverLog, serverGradleLog);
    }

    private static void recent(JsonObject events, String side, BridgeClient bridge) {
        if (bridge == null) {
            return;
        }
        JsonObject request = new JsonObject();
        request.addProperty("tail", true);
        request.addProperty("limit", 32);
        try {
            events.add(side, bridge.postData("/events", request, 2000));
        } catch (RuntimeException ignored) {
            events.add(side, null);
        }
    }

    public static void writeFailureArtifacts(
            Path artifactsDir,
            StepFailure failure,
            Diagnostics diagnostics,
            BridgeClient client,
            ProfileManager.PreparedProfile profile,
            Path repoRoot
    ) throws IOException {
        Files.createDirectories(artifactsDir);
        if (diagnostics.clientState() != null) {
            writeEnvelope(artifactsDir.resolve("state.json"), diagnostics.clientState());
        }
        if (diagnostics.serverState() != null) {
            writeEnvelope(artifactsDir.resolve("server-state.json"), diagnostics.serverState());
        }
        if (diagnostics.screenTree() != null) {
            writeEnvelope(artifactsDir.resolve("screen.json"), diagnostics.screenTree());
        }
        boolean hasScreenshot = false;
        if (failure != null && failure.screenshotPath() != null && Files.isRegularFile(failure.screenshotPath())) {
            Files.copy(failure.screenshotPath(), artifactsDir.resolve("screenshot.png"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            hasScreenshot = true;
        } else if (client != null) {
            try {
                JsonObject request = new JsonObject();
                request.addProperty("settleFrames", 1);
                request.addProperty("freezePanorama", false);
                BridgeClient.Screenshot screenshot = client.postScreenshot(request, 20_000);
                Files.write(artifactsDir.resolve("screenshot.png"), screenshot.png());
                hasScreenshot = true;
            } catch (Exception ignored) {
            }
        }
        if (failure != null && failure.diffPath() != null && Files.isRegularFile(failure.diffPath())) {
            Files.copy(failure.diffPath(), artifactsDir.resolve("diff.png"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        Map<String, Object> diagnosticsMap = new LinkedHashMap<>();
        diagnosticsMap.put("error", ReportSanitizer.sanitize(failure == null ? null : failure.getMessage(), repoRoot));
        diagnosticsMap.put("stepIndex", failure == null ? null : failure.stepIndex());
        diagnosticsMap.put("action", failure == null ? null : failure.action());
        diagnosticsMap.putAll(diagnostics.toMap());
        diagnosticsMap.put("hasScreenshot", hasScreenshot);
        Files.writeString(artifactsDir.resolve("diagnostics.json"), PRETTY.toJson(diagnosticsMap) + System.lineSeparator(), StandardCharsets.UTF_8);
    }

    public static void copyLogs(Path artifactsDir, ProfileManager.PreparedProfile profile, boolean dedicated, Path repoRoot) {
        if (profile == null) {
            return;
        }
        copyIfExists(profile.profileDir().resolve("client-exit.json"), artifactsDir.resolve("client-exit.json"), repoRoot);
        copyIfExists(profile.clientGameDir().resolve("logs/latest.log"), artifactsDir.resolve("client.log"), repoRoot);
        copyIfExists(profile.clientGradleLog(), artifactsDir.resolve("client-gradle.log"), repoRoot);
        if (dedicated) {
            copyIfExists(profile.profileDir().resolve("server-exit.json"), artifactsDir.resolve("server-exit.json"), repoRoot);
            copyIfExists(profile.serverGameDir().resolve("logs/latest.log"), artifactsDir.resolve("server.log"), repoRoot);
            copyIfExists(profile.serverGradleLog(), artifactsDir.resolve("server-gradle.log"), repoRoot);
        }
    }

    private static void writeEnvelope(Path file, JsonObject data) throws IOException {
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("ok", true);
        envelope.put("data", data);
        Files.writeString(file, PRETTY.toJson(envelope) + System.lineSeparator(), StandardCharsets.UTF_8);
    }

    private static void copyIfExists(Path source, Path destination, Path repoRoot) {
        if (source != null && Files.isRegularFile(source)) {
            try {
                String content = Files.readString(source, StandardCharsets.UTF_8);
                Files.writeString(destination, ReportSanitizer.sanitize(content, repoRoot), StandardCharsets.UTF_8);
            } catch (IOException ignored) {
            }
        }
    }
}
