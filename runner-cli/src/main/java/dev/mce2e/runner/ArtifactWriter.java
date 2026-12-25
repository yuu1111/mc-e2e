package dev.mce2e.runner;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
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
        Files.writeString(artifactsDir.resolve("result.json"), PRETTY.toJson(result) + System.lineSeparator(), StandardCharsets.UTF_8);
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
