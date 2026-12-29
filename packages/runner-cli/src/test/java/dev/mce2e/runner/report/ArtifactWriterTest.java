package dev.mce2e.runner.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mce2e.runner.execution.StepResult;
import dev.mce2e.runner.runtime.RunnerOptions;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ArtifactWriterTest {
    @TempDir
    Path tempDir;

    @Test
    void writesResultAndJUnitXml() throws Exception {
        Path artifacts = tempDir.resolve("artifacts");
        Files.createDirectories(artifacts);
        StepResult pass = new StepResult(0, "waitForScreen", true, 12, "screen=TitleScreen", Map.of());
        StepResult fail = new StepResult(1, "click", false, 100, "Timed out waiting for element", Map.of());
        ArtifactWriter.writeResult(artifacts, "sample", false, 1, 250, false, List.of(pass, fail), "step failed", Map.of("currentScreen", "TitleScreen"));
        JsonObject result = JsonParser.parseString(Files.readString(artifacts.resolve("result.json"))).getAsJsonObject();
        assertFalse(result.get("success").getAsBoolean());
        assertEquals(1, result.get("exitCode").getAsInt());
        assertEquals(2, result.getAsJsonArray("steps").size());
        assertEquals("TitleScreen", result.getAsJsonObject("diagnostics").get("currentScreen").getAsString());

        ArtifactWriter.writeJUnitXml(artifacts, "sample", false, 250, List.of(pass, fail), "step <failed> & more", "diagnostics");
        String xml = Files.readString(artifacts.resolve("junit.xml"));
        assertTrue(xml.contains("<testsuite name=\"sample\" tests=\"1\" failures=\"1\""));
        assertTrue(xml.contains("<failure message=\"step &lt;failed&gt; &amp; more\""));
        assertTrue(xml.contains("<testcase"));
        assertTrue(xml.contains("system-out"));

        ArtifactWriter.writeJUnitXml(artifacts, "sample", true, 250, List.of(pass), null, null);
        String successXml = Files.readString(artifacts.resolve("junit.xml"));
        assertTrue(successXml.contains("failures=\"0\""));
        assertFalse(successXml.contains("<failure"));
    }

    @Test
    void timingsIdentifyLoaderSeparatelyFromLaunchMode() throws Exception {
        var options = new RunnerOptions(tempDir, null, tempDir.resolve("profile"), tempDir, "test", null,
                false, 1000, true, null, false, true, null, null, false, RunnerOptions.Loader.FABRIC);
        ArtifactWriter.writeTimings(tempDir, Map.of("totalMs", 20L), true, options);
        var report = JsonParser.parseString(Files.readString(tempDir.resolve("timings.json"))).getAsJsonObject();
        assertEquals("fabric", report.get("loader").getAsString());
        assertEquals("gradle", report.get("launchMode").getAsString());
        assertEquals("dedicated", report.get("serverMode").getAsString());
    }

    @Test
    void sanitizesScenarioNames() {
        assertEquals("title-smoke", ArtifactWriter.sanitizeName("title-smoke"));
        assertEquals("a_b", ArtifactWriter.sanitizeName("a/b"));
        assertEquals("scenario", ArtifactWriter.sanitizeName(".."));
    }
}
