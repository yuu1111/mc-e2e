package dev.mce2e.runner.execution;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.snapshot.SnapshotDiff;
import dev.mce2e.runner.runtime.BridgeClient;
import dev.mce2e.runner.runtime.ProcessDiagnostics;
import dev.mce2e.runner.runtime.ProfileManager;
import dev.mce2e.scenario.Scenario;
import dev.mce2e.scenario.parser.ScenarioParser;
import dev.mce2e.scenario.step.ElementSelector;
import dev.mce2e.scenario.step.ScenarioStep;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class StepExecutor {
    private final BridgeClient client;
    private final BridgeClient server;
    private final Path scenarioPath;
    private final ProfileManager.PreparedProfile profile;
    private final boolean updateSnapshots;
    private final Scenario.ServerMode serverMode;
    private final Map<String, Long> marks = new LinkedHashMap<>();
    private boolean recording;

    public StepExecutor(
            BridgeClient client,
            BridgeClient server,
            Path scenarioPath,
            ProfileManager.PreparedProfile profile,
            boolean updateSnapshots
    ) {
        this(client, server, scenarioPath, profile, updateSnapshots, Scenario.ServerMode.INTEGRATED);
    }

    public StepExecutor(
            BridgeClient client,
            BridgeClient server,
            Path scenarioPath,
            ProfileManager.PreparedProfile profile,
            boolean updateSnapshots,
            Scenario.ServerMode serverMode
    ) {
        this.client = client;
        this.server = server;
        this.scenarioPath = scenarioPath;
        this.profile = profile;
        this.updateSnapshots = updateSnapshots;
        this.serverMode = serverMode;
    }

    public StepResult execute(ScenarioStep step, int index) {
        ProcessDiagnostics.phase("steps");
        try {
            return perform(step, index);
        } catch (StepFailure failure) {
            if (recording) {
                JsonObject stop = new JsonObject();
                stop.addProperty("mode", "stop");
                try {
                    client.postData("/record", stop, 10000);
                } catch (RuntimeException cleanup) {
                    failure.addSuppressed(cleanup);
                }
                recording = false;
            }
            throw failure;
        }
    }

    private StepResult perform(ScenarioStep step, int index) {
        long start = System.nanoTime();
        try {
            ProcessDiagnostics.check();
            Outcome outcome = switch (step) {
                case ScenarioStep.WaitForScreen s -> waitForScreen(s);
                case ScenarioStep.WaitForState s -> waitForState(s);
                case ScenarioStep.WaitForElement s -> waitForElementStep(s);
                case ScenarioStep.Click s -> click(s);
                case ScenarioStep.TypeText s -> typeText(s);
                case ScenarioStep.Key s -> key(s);
                case ScenarioStep.Operation s -> operation(s);
                case ScenarioStep.Command s -> command(s);
                case ScenarioStep.AssertState s -> assertState(s);
                case ScenarioStep.ExpectScreenshot s -> expectScreenshot(s);
            };
            return new StepResult(index, step.action(), true, elapsedMs(start), outcome.message(), outcome.details());
        } catch (StepFailure failure) {
            throw failure.withContext(index, step.action());
        } catch (BridgeClient.BridgeCallException e) {
            throw new StepFailure(e.getMessage(), null, null, null).withContext(index, step.action());
        } catch (BridgeClient.BridgeStartupException e) {
            throw new StepFailure(e.getMessage(), null, null, null).withContext(index, step.action());
        } catch (RuntimeException e) {
            throw new StepFailure("Unexpected error: " + e.getMessage(), null, null, null).withContext(index, step.action());
        }
    }

    private Outcome waitForScreen(ScenarioStep.WaitForScreen step) {
        JsonObject expected = new JsonObject();
        if (step.screen() == null) {
            expected.add("screen", JsonNull.INSTANCE);
        } else {
            expected.addProperty("screen", step.screen());
        }
        ConditionPoller.await("screen '" + step.screen() + "'", step.timeoutMs(), () -> {
            try {
                return JsonMatcher.matches(expected, client.getState());
            } catch (RuntimeException e) {
                return false;
            }
        });
        return new Outcome("screen=" + (step.screen() == null ? "(none)" : step.screen()), Map.of());
    }

    private Outcome waitForState(ScenarioStep.WaitForState step) {
        if (step.server() != null) {
            ensureServer(step.timeoutMs());
        }
        Map<String, Object> details = new LinkedHashMap<>();
        ConditionPoller.await("client/server state", step.timeoutMs(), ConditionPoller.DEFAULT_INTERVAL_MS, () -> {
            try {
                if (step.client() != null) {
                    JsonObject actual = client.getState();
                    if (step.client().has("footingSectionRendered") && actual.has("footingRender")) {
                        details.put("footingRender", actual.get("footingRender"));
                    }
                    if (!JsonMatcher.matches(step.client(), actual)) {
                        return false;
                    }
                }
                if (step.server() != null && !JsonMatcher.matches(step.server(), server.getState())) {
                    return false;
                }
                return true;
            } catch (RuntimeException e) {
                return false;
            }
        }, details);
        return new Outcome("state matched", Map.of());
    }

    private Outcome waitForElementStep(ScenarioStep.WaitForElement step) {
        JsonObject node = waitForElement(step.selector(), step.timeoutMs());
        return new Outcome("element found: " + step.selector().describe() + " path=" + string(node, "path"), elementDetails(node));
    }

    private Outcome click(ScenarioStep.Click step) {
        JsonObject node = waitForElement(step.selector(), step.timeoutMs());
        String path = string(node, "path");
        JsonObject request = new JsonObject();
        request.addProperty("path", path);
        JsonObject result = client.postData("/click", request, step.timeoutMs());
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("path", path);
        details.put("result", result);
        return new Outcome("clicked " + step.selector().describe() + " -> " + path, details);
    }

    private Outcome typeText(ScenarioStep.TypeText step) {
        JsonObject node = waitForElement(step.selector(), step.timeoutMs());
        String path = string(node, "path");
        JsonObject request = new JsonObject();
        request.addProperty("path", path);
        request.addProperty("text", step.text());
        JsonObject result = client.postData("/text", request, step.timeoutMs());
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("path", path);
        details.put("result", result);
        return new Outcome("typed into " + step.selector().describe() + " -> " + path, details);
    }

    private Outcome key(ScenarioStep.Key step) {
        JsonObject request = new JsonObject();
        request.addProperty("key", step.key());
        if (!step.modifiers().isEmpty()) {
            JsonArray modifiers = new JsonArray();
            for (String modifier : step.modifiers()) {
                modifiers.add(modifier);
            }
            request.add("modifiers", modifiers);
        }
        if (step.repeat()) {
            request.addProperty("repeat", true);
        }
        JsonObject result = client.postData("/key", request, step.timeoutMs());
        if (result.has("success") && !result.get("success").getAsBoolean()) {
            throw new StepFailure("Key rejected: " + string(result, "reason"), null, null, Map.of("result", result));
        }
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("result", result);
        return new Outcome("key=" + step.key(), details);
    }

    private Outcome event(ScenarioStep.Operation step) {
        JsonObject args = step.request();
        String side = args.has("side") ? args.get("side").getAsString() : "client";
        BridgeClient bridge = side.equals("client") ? client : server;
        JsonObject query = new JsonObject();
        if (step.action().equals("markEvents")) {
            query.addProperty("limit", 1);
            query.addProperty("tail", true);
            long seq = bridge.postData("/events", query, step.timeoutMs()).get("latest").getAsLong();
            marks.put(side, seq);
            return new Outcome("Marked " + side, Map.of("seq", seq));
        }
        long after = args.has("after") ? args.get("after").getAsLong() : marks.getOrDefault(side, 0L);
        query.addProperty("after", after);
        query.addProperty("limit", 512);
        query.add("type", args.get("type"));
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("side", side);
        details.put("after", after);
        String description = side + " event " + query.get("type") + " matching " + step.expect();
        java.util.function.BooleanSupplier match = () -> {
            long end = -1;
            do {
                JsonObject page = bridge.postData("/events", query, step.timeoutMs());
                if (end < 0) {
                    end = page.get("latest").getAsLong();
                }
                if (page.get("dropped").getAsLong() > 0) {
                    throw new StepFailure("Event history lost: " + page.get("dropped"), null, null, details);
                }
                for (JsonElement entry : page.getAsJsonArray("events")) {
                    JsonObject event = entry.getAsJsonObject();
                    if (event.get("seq").getAsLong() > end) {
                        break;
                    }
                    if (JsonMatcher.matches(step.expect(), event.get("data"))) {
                        details.put("event", event);
                        return true;
                    }
                }
                query.addProperty("after", Math.min(end, page.get("next").getAsLong()));
            } while (query.get("after").getAsLong() < end);
            return false;
        };
        if (step.action().equals("waitForEvent")) {
            ConditionPoller.await(description, step.timeoutMs(), match);
        } else if (!match.getAsBoolean()) {
            throw new StepFailure("Missing " + description, null, null, details);
        }
        return new Outcome(description, details);
    }

    private Outcome semantic(ScenarioStep.Operation step) {
        JsonObject query = new JsonObject();
        query.add("id", step.request().get("id"));
        String description = "semantic " + query.get("id") + " matching " + step.expect();
        Map<String, Object> details = new LinkedHashMap<>();
        java.util.function.BooleanSupplier match = () -> {
            JsonObject result = client.postData("/semantic", query, step.timeoutMs());
            details.put("result", result);
            return result.has("semantic") && JsonMatcher.matches(step.expect(), result.get("semantic"));
        };
        if (step.action().equals("waitForSemantic")) {
            ConditionPoller.await(description, step.timeoutMs(), match);
        } else if (!match.getAsBoolean()) {
            throw new StepFailure("Missing " + description, null, null, details);
        }
        if (step.action().equals("clickSemantic")) {
            JsonObject clicked = client.postData("/click", query, step.timeoutMs());
            details.put("click", clicked);
            if (clicked.has("success") && !clicked.get("success").getAsBoolean()) {
                throw new StepFailure("Click rejected: " + clicked.get("reason"), null, null, details);
            }
        }
        return new Outcome(description, details);
    }

    private Outcome operation(ScenarioStep.Operation step) {
        if (step.action().endsWith("Semantic")) {
            return semantic(step);
        }
        if (step.action().equals("markEvents") || step.action().endsWith("Event")) {
            return event(step);
        }
        String path = switch (step.action()) {
            case "waitForInferred", "assertInferred", "clickInferred", "hover" -> "/infer";
            case "assertServer" -> "/read";
            case "inspect" -> "/inspect";
            case "operate" -> "/semantic";
            case "goto" -> "/goto";
            case "record" -> "/record";
            case "look", "move", "interact", "place", "dig", "attack", "give", "teleport" -> "/gameplay";
            case "key", "mouse", "observe", "waitFrames", "logs", "bench", "frame", "resize" -> "/" + step.action();
            default -> throw new IllegalArgumentException("Unknown operation: " + step.action());
        };
        Map<String, Object> details = new LinkedHashMap<>();
        boolean serverQuery = step.action().equals("inspect") || step.action().equals("assertServer");
        if (serverQuery) {
            ensureServer(step.timeoutMs());
        }
        if (serverQuery || step.action().equals("observe") || step.action().equals("waitForInferred")) {
            try {
                ConditionPoller.await("observation " + step.expect(), step.timeoutMs(), () -> {
                    JsonObject actual = (serverQuery ? server : client).postData(path, step.request(), step.timeoutMs());
                    details.put("result", actual);
                    return JsonMatcher.matches(step.expect(), actual);
                });
            } catch (StepFailure e) {
                throw new StepFailure(e.getMessage() + "; last=" + details.get("result"), null, null, details);
            }
        } else {
            long grace = step.action().equals("goto") ? 12_000 : 2_000;
            JsonObject request = step.request().deepCopy();
            if (step.action().equals("record")) {
                request.remove("action");
                request.remove("timeoutMs");
            }
            boolean ticks = path.equals("/record") && request.get("mode").getAsString().equals("ticks");
            if (ticks) {
                ensureServer(step.timeoutMs());
            }
            JsonObject result = ticks ? TickRecording.capture(client, server, request, step.timeoutMs())
                    : client.postData(path, request, step.timeoutMs() + grace);
            if (step.action().equals("record")) {
                recording = !request.get("mode").getAsString().equals("stop");
            }
            details.put("result", result);
            if (!JsonMatcher.matches(step.expect(), result)) {
                throw new StepFailure(step.action() + " expected=" + step.expect() + " reason=" + string(result, "reason"),
                        null, null, details);
            }
        }
        return new Outcome(step.action() + " response matched", details);
    }

    private Outcome command(ScenarioStep.Command step) {
        ensureServer(step.timeoutMs());
        JsonObject request = new JsonObject();
        request.addProperty("command", step.command());
        JsonObject result = server.postData("/command", request, step.timeoutMs());
        boolean success = result.has("success") && result.get("success").getAsBoolean();
        if (!success && !step.allowFailure()) {
            throw new StepFailure("Command failed: " + step.command() + " output=" + result.get("output"), null, null, null);
        }
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("result", result);
        return new Outcome("command=" + step.command(), details);
    }

    private Outcome assertState(ScenarioStep.AssertState step) {
        if (step.client() != null) {
            JsonObject actual = client.getState();
            if (!JsonMatcher.matches(step.client(), actual)) {
                throw new StepFailure("Client state assertion failed: expected=" + step.client() + " actual=" + actual, null, null, null);
            }
        }
        if (step.server() != null) {
            ensureServer(10_000L);
            JsonObject actual = server.getState();
            if (!JsonMatcher.matches(step.server(), actual)) {
                throw new StepFailure("Server state assertion failed: expected=" + step.server() + " actual=" + actual, null, null, null);
            }
        }
        return new Outcome("state assertion passed", Map.of());
    }

    private Outcome expectScreenshot(ScenarioStep.ExpectScreenshot step) {
        JsonObject request = new JsonObject();
        request.addProperty("settleFrames", step.settleFrames());
        request.addProperty("freezePanorama", step.freezePanorama());
        BridgeClient.Screenshot screenshot = client.postScreenshot(request, 20_000L);
        String contentType = screenshot.header("content-type");
        if (contentType == null || !contentType.startsWith("image/png")) {
            throw new StepFailure("Screenshot response was not image/png: " + contentType, null, null, null);
        }
        verifyScreenshotMetadata(screenshot);
        Path snapshotDir = ScenarioParser.snapshotDirectory(scenarioPath);
        Path snapshotPath = snapshotDir.resolve(step.name() + ".png");
        Path actualPath;
        try {
            actualPath = Files.createTempFile("mce2e-actual-", ".png");
            Files.write(actualPath, screenshot.png());
        } catch (IOException e) {
            throw new StepFailure("Could not write captured screenshot: " + e.getMessage(), null, null, null);
        }
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("snapshot", relativeToScenario(snapshotPath));
        details.put("width", intHeader(screenshot, "x-mce2e-width"));
        details.put("height", intHeader(screenshot, "x-mce2e-height"));
        details.put("bytes", screenshot.png().length);
        details.put("sha256", screenshot.header("x-mce2e-sha256"));
        details.put("screen", screenshot.header("x-mce2e-screen"));
        details.put("windowWidth", intHeader(screenshot, "x-mce2e-window-width"));
        details.put("windowHeight", intHeader(screenshot, "x-mce2e-window-height"));
        details.put("guiScale", intHeader(screenshot, "x-mce2e-gui-scale"));
        details.put("language", screenshot.header("x-mce2e-language"));
        SnapshotDiff.Options options = new SnapshotDiff.Options(step.channelThreshold(), step.maxDiffPixelRatio(),
                step.region(), step.masks());
        if (step.region() != null) {
            details.put("region", step.region());
        }
        if (!step.masks().isEmpty()) {
            details.put("masks", step.masks());
        }
        try {
            options.validateDimensions(intHeader(screenshot, "x-mce2e-width"), intHeader(screenshot, "x-mce2e-height"));
        } catch (IllegalArgumentException e) {
            throw new StepFailure("Invalid comparison area: " + e.getMessage(), actualPath, null, details);
        }
        if (updateSnapshots) {
            try {
                Files.createDirectories(snapshotDir);
                Files.write(snapshotPath, screenshot.png());
                Files.deleteIfExists(actualPath);
            } catch (IOException e) {
                throw new StepFailure("Could not update snapshot: " + e.getMessage(), null, null, details);
            }
            details.put("updated", true);
            return new Outcome("snapshot updated: " + relativeToScenario(snapshotPath), details);
        }
        if (!Files.isRegularFile(snapshotPath)) {
            throw new StepFailure("Snapshot not found: " + snapshotPath + ". Run with --update-snapshots to create it.", actualPath, null, details);
        }
        SnapshotDiff.Result result;
        try {
            result = SnapshotDiff.compare(snapshotPath, actualPath, options);
        } catch (IOException | IllegalArgumentException e) {
            throw new StepFailure("Could not compare snapshot: " + e.getMessage(), actualPath, null, details);
        }
        details.put("result", result);
        if (!result.match()) {
            Path diffPath = null;
            try {
                if (result.sameDimensions()) {
                    diffPath = Files.createTempFile("mce2e-diff-", ".png");
                    SnapshotDiff.writeDiffImage(snapshotPath, actualPath, options, diffPath);
                }
            } catch (IOException e) {
                diffPath = null;
            }
            throw new StepFailure(
                    "Snapshot mismatch for '" + step.name() + "': diffPixels=" + result.diffPixels() + "/" + result.totalPixels()
                            + ", diffPixelRatio=" + result.diffPixelRatio() + ", maxChannelDelta=" + result.maxChannelDelta(),
                    actualPath, diffPath, details);
        }
        try {
            Files.deleteIfExists(actualPath);
        } catch (IOException ignored) {
        }
        return new Outcome("snapshot matched: " + relativeToScenario(snapshotPath), details);
    }

    private void verifyScreenshotMetadata(BridgeClient.Screenshot screenshot) {
        if (profile == null) {
            return;
        }
        verifyHeader(screenshot, "x-mce2e-protocol-version", Protocol.VERSION);
        verifyHeader(screenshot, "x-mce2e-window-width", Integer.toString(profile.profile().windowWidth()));
        verifyHeader(screenshot, "x-mce2e-window-height", Integer.toString(profile.profile().windowHeight()));
        verifyHeader(screenshot, "x-mce2e-gui-scale", Integer.toString(profile.profile().guiScale()));
        verifyHeader(screenshot, "x-mce2e-language", profile.profile().language());
    }

    private static void verifyHeader(BridgeClient.Screenshot screenshot, String name, String expected) {
        String actual = screenshot.header(name);
        if (!expected.equals(actual)) {
            throw new StepFailure("Screenshot metadata mismatch for " + name + ": expected=" + expected + " actual=" + actual, null, null, null);
        }
    }

    private JsonObject waitForElement(ElementSelector selector, long timeoutMs) {
        JsonObject[] found = new JsonObject[1];
        ConditionPoller.await("element " + selector.describe(), timeoutMs, () -> {
            try {
                JsonObject screen = client.getScreen();
                JsonElement rootElement = screen.get("root");
                if (rootElement == null || !rootElement.isJsonObject()) {
                    return false;
                }
                List<JsonObject> matches = new ArrayList<>();
                collectMatches(rootElement.getAsJsonObject(), selector, matches, true);
                if (matches.size() > 1) {
                    throw new StepFailure("Ambiguous element selector " + selector.describe() + ": " + matches.size() + " matches", null, null, null);
                }
                if (matches.size() != 1) {
                    return false;
                }
                JsonObject node = matches.get(0);
                if (node.has("enabled") && !node.get("enabled").getAsBoolean()) {
                    return false;
                }
                found[0] = node;
                return true;
            } catch (BridgeClient.BridgeCallException e) {
                if ("NO_SCREEN".equals(e.code())) {
                    return false;
                }
                throw e;
            }
        });
        return found[0];
    }

    private static void collectMatches(JsonObject node, ElementSelector selector, List<JsonObject> matches, boolean root) {
        boolean matched;
        if (selector.path() != null) {
            matched = selector.path().equals(string(node, "path"));
        } else if (root) {
            matched = false;
        } else if (selector.label() != null) {
            matched = selector.label().equals(string(node, "label"));
        } else {
            matched = selector.labelKey().equals(string(node, "labelKey"));
        }
        if (matched) {
            matches.add(node);
        }
        JsonElement children = node.get("children");
        if (children != null && children.isJsonArray()) {
            for (JsonElement child : children.getAsJsonArray()) {
                if (child.isJsonObject()) {
                    collectMatches(child.getAsJsonObject(), selector, matches, false);
                }
            }
        }
    }

    private void ensureServer(long timeoutMs) {
        if (server == null) {
            throw new StepFailure("Server bridge is not configured", null, null, null);
        }
        boolean dedicated = serverMode == Scenario.ServerMode.DEDICATED;
        Path latestLog = profile == null ? null
                : (dedicated ? profile.serverGameDir() : profile.clientGameDir()).resolve("logs/latest.log");
        Path gradleLog = profile == null ? null : (dedicated ? profile.serverGradleLog() : profile.clientGradleLog());
        server.waitReady(timeoutMs, null, latestLog, gradleLog);
    }

    private Map<String, Object> elementDetails(JsonObject node) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("path", string(node, "path"));
        details.put("type", string(node, "type"));
        details.put("label", string(node, "label"));
        details.put("labelKey", string(node, "labelKey"));
        return details;
    }

    private String relativeToScenario(Path path) {
        try {
            return scenarioPath.toAbsolutePath().getParent().relativize(path.toAbsolutePath()).toString();
        } catch (RuntimeException e) {
            return path.toString();
        }
    }

    private static int intHeader(BridgeClient.Screenshot screenshot, String name) {
        String value = screenshot.header(name);
        if (value == null) {
            return -1;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static String string(JsonObject object, String name) {
        JsonElement element = object.get(name);
        return element == null || element.isJsonNull() ? null : element.getAsString();
    }

    private static long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000L;
    }

    private record Outcome(String message, Map<String, Object> details) {}
}
