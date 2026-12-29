package dev.mce2e.runner.execution;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mce2e.protocol.http.BinaryResponse;
import dev.mce2e.protocol.http.BridgeHttpServer;
import dev.mce2e.protocol.http.BridgeSettings;
import dev.mce2e.protocol.snapshot.SnapshotDiff;
import dev.mce2e.runner.runtime.BridgeClient;
import dev.mce2e.runner.runtime.ProfileManager;
import dev.mce2e.scenario.parser.ScenarioParser;
import dev.mce2e.scenario.step.ElementSelector;
import dev.mce2e.scenario.step.ScenarioStep;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StepExecutorTest {
    private static final String TOKEN = "step-test-token";

    @TempDir
    Path tempDir;

    private BridgeHttpServer server;
    private BridgeClient client;
    private ProfileManager.PreparedProfile profile;
    private final AtomicReference<JsonObject> state = new AtomicReference<>();
    private final AtomicReference<byte[]> screenshotBytes = new AtomicReference<>();
    private final AtomicReference<String> screenshotLanguage = new AtomicReference<>();

    @BeforeEach
    void setUp() throws Exception {
        Path discoveryFile = tempDir.resolve("mce2e-client.json");
        profile = ProfileManager.prepare(tempDir.resolve("profile"), ProfileManager.defaultProfile());
        state.set(json("{\"inWorld\":false,\"screen\":\"TitleScreen\"}"));
        screenshotBytes.set(png(0xFF112233));
        screenshotLanguage.set("en_us");
        server = new BridgeHttpServer(new BridgeSettings("client", 0, TOKEN, discoveryFile), "fake_mod", "0.0.0");
        server.register("GET", "/state", request -> state.get());
        server.register("POST", "/record", request -> {
            state.set(request);
            return Map.of("success", true);
        });
        server.register("POST", "/infer", request -> {
            if (request.has("op")) {
                state.set(request);
                return Map.of("success", true);
            }
            return state.get().has("op") ? Map.of("success", true, "element", Map.of("slot", 0))
                    : Map.of("success", false, "reason", "not_found");
        });
        server.register("POST", "/semantic", request -> Map.of("success", true,
                "semantic", Map.of("id", "power", "state", Map.of("checked", false))));
        server.register("POST", "/events", request -> {
            long offset = request.get("after").getAsLong();
            return Map.of("dropped", 0, "latest", 513, "next", offset == 0 ? 512 : 513,
                    "events", List.of(Map.of("seq", offset + 1, "data", Map.of("ready", offset == 512))));
        });
        server.register("POST", "/gameplay", request -> {
            state.set(request);
            return Map.of("success", false, "reason", "out_of_reach");
        });
        server.register("POST", "/waitFrames", request -> Map.of("success", true, "frames", 4));
        server.register("GET", "/screen", request -> screenTree());
        server.register("POST", "/click", request -> {
            state.set(json("{\"inWorld\":false,\"screen\":\"SelectWorldScreen\"}"));
            return Map.of("clicked", true, "path", request.get("path").getAsString());
        });
        server.register("POST", "/text", request -> Map.of("value", request.get("text").getAsString()));
        server.register("POST", "/key", request -> Map.of("handled", true, "screenAfter", "TitleScreen"));
        server.register("POST", "/screenshot", request -> new BinaryResponse(screenshotBytes.get(), "image/png", Map.of(
                "X-Mce2e-Protocol-Version", "1",
                "X-Mce2e-Width", "4",
                "X-Mce2e-Height", "4",
                "X-Mce2e-Window-Width", "1280",
                "X-Mce2e-Window-Height", "720",
                "X-Mce2e-Gui-Scale", "2",
                "X-Mce2e-Language", screenshotLanguage.get(),
                "X-Mce2e-Sha256", "test-sha",
                "X-Mce2e-Screen", "TitleScreen")));
        int port = server.start();
        client = new BridgeClient(discoveryFile, "client", port, TOKEN);
        client.waitReady(2000, null, null, null);
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop();
        }
    }

    @Test
    void footingTimeoutKeepsTheObservationFromTheFailedPoll() {
        state.set(json("""
                {"footingSectionRendered":false,"footingRender":{"reason":"staleMesh","compileStartNanos":15,"updateNanos":20}}
                """));
        StepExecutor executor = new StepExecutor(client, null, tempDir.resolve("scenario.json"), profile, false);
        var wait = new ScenarioStep.WaitForState(json("{\"footingSectionRendered\":true}"), null, 0);
        StepFailure failure = assertThrows(StepFailure.class, () -> executor.execute(wait, 0));
        assertTrue(failure.getMessage().contains("Timed out"));
        assertEquals(state.get().get("footingRender"), failure.details().get("footingRender"));
    }

    @Test
    void executesClientSteps() {
        StepExecutor executor = new StepExecutor(client, null, tempDir.resolve("scenario.json"), profile, false);
        assertTrue(executor.execute(new ScenarioStep.WaitForScreen("TitleScreen", 1000), 0).success());
        assertTrue(executor.execute(new ScenarioStep.WaitForElement(new ElementSelector(null, null, "menu.singleplayer"), 1000), 1).success());
        assertTrue(executor.execute(new ScenarioStep.Click(new ElementSelector(null, null, "menu.singleplayer"), 1000), 2).success());
        assertEquals("SelectWorldScreen", state.get().get("screen").getAsString());
        assertTrue(executor.execute(new ScenarioStep.AssertState(json("{\"screen\":\"SelectWorldScreen\"}"), null), 3).success());
        assertTrue(executor.execute(new ScenarioStep.TypeText(new ElementSelector("screen/0", null, null), "abc", 1000), 4).success());
        assertTrue(executor.execute(new ScenarioStep.Key("escape", List.of(), false, 1000), 5).success());
    }

    @Test
    void inferredStepsUseSelectorsWithoutLeakingActionOrTimeoutIntoTheBridge() {
        var steps = ScenarioParser.parse("""
                {"steps":[
                  {"action":"assertInferred","slot":0,"expect":{"success":false,"reason":"not_found"}},
                  {"action":"hover","slot":0,"timeoutMs":2000},
                  {"action":"waitForInferred","slot":0,"expect":{"element":{"slot":0}}},
                  {"action":"clickInferred","labelKey":"menu.options"}
                ]}
                """, "inferred").steps();
        var executor = new StepExecutor(client, null, tempDir.resolve("scenario.json"), profile, false);
        executor.execute(steps.get(0), 0);
        executor.execute(steps.get(1), 1);
        assertEquals(json("{op:hover,slot:0}"), state.get());
        executor.execute(steps.get(2), 2);
        executor.execute(steps.get(3), 3);
        assertEquals(json("{op:click,labelKey:'menu.options'}"), state.get());
    }

    @Test
    void failedSemanticCheckFinalizesTheActiveClip() {
        var steps = ScenarioParser.parse("""
                {"steps":[
                  {"action":"record","mode":"start","name":"test"},
                  {"action":"record","mode":"frames","frames":1},
                  {"action":"assertSemantic","id":"power","expect":{"state":{"checked":true}}},
                  {"action":"record","mode":"stop"}
                ]}
                """, "actions").steps();
        var executor = new StepExecutor(client, null, tempDir.resolve("scenario.json"), profile, false);
        executor.execute(steps.get(0), 0);
        executor.execute(steps.get(1), 1);
        assertThrows(StepFailure.class, () -> executor.execute(steps.get(2), 2));
        assertEquals("stop", state.get().get("mode").getAsString());
    }

    @Test
    void immediateAssertionChecksTheNextPageOfRetainedEvents() {
        var step = ScenarioParser.parse("""
                {"steps":[{"action":"assertEvent","side":"client","type":"signal","expect":{"ready":true}}]}
                """, "actions").steps().getFirst();
        var executor = new StepExecutor(client, null, tempDir.resolve("scenario.json"), profile, false);
        assertTrue(executor.execute(step, 0).success());
    }

    @Test
    void requiresSuccessUnlessAnExplicitRejectionIsExpected() {
        var steps = ScenarioParser.parse("""
                {"steps":[
                  {"action":"dig","x":7,"y":8,"z":9,"expect":{"success":false,"reason":"out_of_reach"}},
                  {"action":"dig","x":7,"y":8,"z":9},
                  {"action":"waitFrames","frames":5,"expect":{"frames":5}}
                ]}
                """, "actions").steps();
        StepExecutor executor = new StepExecutor(client, null, tempDir.resolve("scenario.json"), profile, false);
        assertTrue(executor.execute(steps.getFirst(), 0).success());
        assertEquals("dig", state.get().get("action").getAsString());
        assertEquals(7, state.get().get("x").getAsInt());
        assertTrue(!state.get().has("expect"));
        StepFailure failure = assertThrows(StepFailure.class, () -> executor.execute(steps.get(1), 1));
        assertTrue(failure.getMessage().contains("out_of_reach"));
        assertThrows(StepFailure.class, () -> executor.execute(steps.get(2), 2));
    }

    @Test
    void countsPixelsInTheScenarioRegionMinusMasks() {
        Path path = tempDir.resolve("regions.json");
        var step = ScenarioParser.parse("""
                {"steps":[{"action":"expectScreenshot","name":"area","freezePanorama":false,"settleFrames":0,
                  "region":{"x":1,"y":1,"width":3,"height":2},
                  "masks":[{"x":0,"y":0,"width":2,"height":2}]}]}
                """, "regions").steps().getFirst();
        new StepExecutor(client, null, path, profile, true).execute(step, 0);
        var result = new StepExecutor(client, null, path, profile, false).execute(step, 0);
        assertEquals(5, ((SnapshotDiff.Result) result.details().get("result")).totalPixels());
    }

    @Test
    void missingElementTimesOutWithContext() {
        StepExecutor executor = new StepExecutor(client, null, tempDir.resolve("scenario.json"), profile, false);
        StepFailure failure = assertThrows(StepFailure.class, () -> executor.execute(
                new ScenarioStep.Click(new ElementSelector(null, null, "no.such.key"), 30), 7));
        assertTrue(failure.getMessage().contains("Timed out"));
        assertEquals(7, failure.stepIndex());
        assertEquals("click", failure.action());
    }

    @Test
    void updatesComparesAndDetectsSnapshotMismatch() throws Exception {
        Path scenarioPath = tempDir.resolve("scenario.json");
        ScenarioStep.ExpectScreenshot step = new ScenarioStep.ExpectScreenshot("title", 0, false, 8, 0.001);
        StepExecutor updater = new StepExecutor(client, null, scenarioPath, profile, true);
        assertTrue(updater.execute(step, 0).success());
        Path snapshot = tempDir.resolve("scenario-snapshots/title.png");
        assertTrue(Files.isRegularFile(snapshot));

        StepExecutor comparer = new StepExecutor(client, null, scenarioPath, profile, false);
        StepResult matched = comparer.execute(step, 1);
        assertTrue(matched.success());
        SnapshotDiff.Result result = (SnapshotDiff.Result) matched.details().get("result");
        assertTrue(result.match());
        assertEquals(0, result.diffPixels());

        screenshotBytes.set(png(0xFFFF0000));
        StepFailure failure = assertThrows(StepFailure.class, () -> comparer.execute(step, 2));
        assertTrue(failure.getMessage().contains("Snapshot mismatch"));
        assertNotNull(failure.screenshotPath());
        assertNotNull(failure.diffPath());
        SnapshotDiff.Result mismatch = (SnapshotDiff.Result) failure.details().get("result");
        assertEquals(16, mismatch.diffPixels());
    }

    @Test
    void rejectsScreenshotMetadataMismatch() {
        screenshotLanguage.set("ja_jp");
        StepExecutor executor = new StepExecutor(client, null, tempDir.resolve("scenario.json"), profile, false);
        StepFailure failure = assertThrows(StepFailure.class,
                () -> executor.execute(new ScenarioStep.ExpectScreenshot("title", 0, false, 8, 0.001), 0));
        assertTrue(failure.getMessage().contains("Screenshot metadata mismatch"));
        assertTrue(failure.getMessage().contains("x-mce2e-language"));
    }

    private static JsonObject screenTree() {
        return json("""
                {
                  "screen": "TitleScreen",
                  "title": "Title Screen",
                  "width": 640,
                  "height": 360,
                  "root": {
                    "path": "screen",
                    "type": "TitleScreen",
                    "kind": "screen",
                    "label": "Title Screen",
                    "labelKey": "narrator.screen.title",
                    "labelType": "translatable",
                    "enabled": true,
                    "visible": true,
                    "focused": false,
                    "children": [
                      {
                        "path": "screen/0",
                        "type": "Button$Plain",
                        "kind": "button",
                        "label": "Singleplayer",
                        "labelKey": "menu.singleplayer",
                        "labelType": "translatable",
                        "enabled": true,
                        "visible": true,
                        "focused": false,
                        "children": []
                      }
                    ]
                  }
                }
                """);
    }

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static byte[] png(int argb) throws Exception {
        BufferedImage image = new BufferedImage(4, 4, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 4; y++) {
            for (int x = 0; x < 4; x++) {
                image.setRGB(x, y, argb);
            }
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }
}
