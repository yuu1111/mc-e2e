package dev.mce2e.runner.report;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.mce2e.runner.execution.StepResult;
import dev.mce2e.runner.runtime.BridgeClient;
import dev.mce2e.runner.runtime.RunnerOptions;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ArtifactWriter {
    private static final Gson PRETTY = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private ArtifactWriter() {}

    public static void writeTimings(Path artifactsDir, Map<String, Long> timings, boolean dedicated, RunnerOptions options) {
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

    public static void writeBridgeMetadata(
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

    public static Path scenarioArtifactsDir(Path artifactsRoot, String scenarioName) {
        return artifactsRoot.resolve(sanitizeName(scenarioName));
    }

    public static String sanitizeName(String name) {
        String sanitized = name == null ? "" : name.replaceAll("[^A-Za-z0-9._-]", "_");
        if (sanitized.isBlank() || sanitized.equals(".") || sanitized.equals("..")) {
            return "scenario";
        }
        return sanitized;
    }

    public static void writeResult(
            Path artifactsDir,
            String scenarioName,
            boolean success,
            int exitCode,
            long durationMs,
            boolean updateSnapshots,
            List<StepResult> steps,
            String errorMessage,
            Map<String, Object> diagnostics
    ) throws IOException {
        writeResult(artifactsDir, scenarioName, success, exitCode, durationMs, updateSnapshots, steps, errorMessage, diagnostics, null);
    }

    public static void writeResult(
            Path artifactsDir,
            String scenarioName,
            boolean success,
            int exitCode,
            long durationMs,
            boolean updateSnapshots,
            List<StepResult> steps,
            String errorMessage,
            Map<String, Object> diagnostics,
            Path repoRoot
    ) throws IOException {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("scenario", scenarioName);
        result.put("success", success);
        result.put("exitCode", exitCode);
        result.put("durationMs", durationMs);
        result.put("updateSnapshots", updateSnapshots);
        result.put("steps", steps);
        if (errorMessage != null) {
            result.put("error", errorMessage);
        }
        if (diagnostics != null) {
            result.put("diagnostics", diagnostics);
        }
        JsonElement json = PRETTY.toJsonTree(result);
        if (repoRoot != null) {
            json = sanitizeJson(json, repoRoot);
        }
        Files.writeString(artifactsDir.resolve("result.json"), PRETTY.toJson(json) + System.lineSeparator(), StandardCharsets.UTF_8);
    }

    public static void writeJUnitXml(
            Path artifactsDir,
            String scenarioName,
            boolean success,
            long durationMs,
            List<StepResult> steps,
            String errorMessage,
            String diagnosticsText
    ) throws IOException {
        writeJUnitXml(artifactsDir, scenarioName, success, durationMs, steps, errorMessage, diagnosticsText, null);
    }

    public static void writeJUnitXml(
            Path artifactsDir,
            String scenarioName,
            boolean success,
            long durationMs,
            List<StepResult> steps,
            String errorMessage,
            String diagnosticsText,
            Path repoRoot
    ) throws IOException {
        if (repoRoot != null) {
            errorMessage = ReportSanitizer.sanitize(errorMessage, repoRoot);
            diagnosticsText = ReportSanitizer.sanitize(diagnosticsText, repoRoot);
        }
        double seconds = durationMs / 1000.0;
        StringBuilder xml = new StringBuilder();
        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>").append('\n');
        xml.append("<testsuite name=\"").append(escapeXml(scenarioName)).append("\" tests=\"1\" failures=\"")
                .append(success ? "0" : "1").append("\" errors=\"0\" skipped=\"0\" time=\"").append(seconds).append("\">\n");
        xml.append("  <testcase classname=\"mc-e2e.runner\" name=\"").append(escapeXml(scenarioName))
                .append("\" time=\"").append(seconds).append("\">\n");
        if (!success) {
            xml.append("    <failure message=\"").append(escapeXml(errorMessage == null ? "Scenario failed" : errorMessage))
                    .append("\" type=\"ScenarioFailure\">").append(escapeXml(diagnosticsText == null ? "" : diagnosticsText)).append("</failure>\n");
        }
        xml.append("    <system-out>").append(escapeXml(stepLog(steps))).append("</system-out>\n");
        xml.append("  </testcase>\n");
        xml.append("</testsuite>\n");
        Files.writeString(artifactsDir.resolve("junit.xml"), xml.toString(), StandardCharsets.UTF_8);
    }

    private static JsonElement sanitizeJson(JsonElement element, Path repoRoot) {
        if (element == null || element.isJsonNull()) {
            return element;
        }
        if (element.isJsonPrimitive()) {
            JsonPrimitive primitive = element.getAsJsonPrimitive();
            if (primitive.isString()) {
                return new JsonPrimitive(ReportSanitizer.sanitize(primitive.getAsString(), repoRoot));
            }
            return primitive;
        }
        if (element.isJsonArray()) {
            JsonArray array = new JsonArray();
            for (JsonElement item : element.getAsJsonArray()) {
                array.add(sanitizeJson(item, repoRoot));
            }
            return array;
        }
        if (element.isJsonObject()) {
            JsonObject object = new JsonObject();
            for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
                object.add(entry.getKey(), sanitizeJson(entry.getValue(), repoRoot));
            }
            return object;
        }
        return element;
    }

    static String stepLog(List<StepResult> steps) {
        StringBuilder log = new StringBuilder();
        for (StepResult step : steps) {
            log.append(step.index()).append(". ").append(step.action()).append(" [")
                    .append(step.success() ? "PASS" : "FAIL").append("] " )
                    .append(step.durationMs()).append(" ms").append('\n');
            if (step.message() != null) {
                log.append("   ").append(step.message()).append('\n');
            }
        }
        return log.toString();
    }

    static String escapeXml(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder escaped = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '&' -> escaped.append("&amp;");
                case '<' -> escaped.append("&lt;");
                case '>' -> escaped.append("&gt;");
                case '\"' -> escaped.append("&quot;");
                case '\'' -> escaped.append("&apos;");
                default -> {
                    if (c == '\t' || c == '\n' || c == '\r' || c >= 0x20) {
                        escaped.append(c);
                    }
                }
            }
        }
        return escaped.toString();
    }
}
