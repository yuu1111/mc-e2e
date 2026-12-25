package dev.mce2e.runner;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import dev.mce2e.scenario.Scenario;
import dev.mce2e.scenario.WorldFixture;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

final class FixtureSetup {
    private static final Gson PRETTY = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final BridgeClient client;
    private final BridgeClient server;
    private final ProfileManager.PreparedProfile profile;
    private final RunnerOptions options;
    private final WorldFixture fixture;
    private final Process clientProcess;
    private final Process serverProcess;
    private final Scenario.ServerMode serverMode;

    FixtureSetup(
            BridgeClient client,
            BridgeClient server,
            ProfileManager.PreparedProfile profile,
            RunnerOptions options,
            WorldFixture fixture,
            Process clientProcess,
            Process serverProcess,
            Scenario.ServerMode serverMode
    ) {
        this.client = client;
        this.server = server;
        this.profile = profile;
        this.options = options;
        this.fixture = fixture;
        this.clientProcess = clientProcess;
        this.serverProcess = serverProcess;
        this.serverMode = serverMode;
    }

    void setup(Path artifactsDir, Map<String, Long> timings) {
        if (fixture.source() == WorldFixture.Source.NEW && serverMode != Scenario.ServerMode.DEDICATED) {
            createWorldViaUi(timings);
        } else {
            long worldStart = System.nanoTime();
            waitForWorldState(120_000L);
            timings.put("fixtureWorldReadyMs", elapsedMs(worldStart));
        }
        long serverStart = System.nanoTime();
        waitForServerReady(timings);
        timings.put("fixtureServerReadyMs", elapsedMs(serverStart));
        JsonObject request = buildApplyRequest();
        if (!request.isEmpty()) {
            long applyStart = System.nanoTime();
            try {
                server.postData("/fixture/apply", request, 30_000L);
            } catch (RuntimeException e) {
                throw new StepFailure("Fixture apply failed: " + e.getMessage(), null, null, null);
            }
            timings.put("fixtureApplyMs", elapsedMs(applyStart));
            long serverVerifyStart = System.nanoTime();
            verifyServerState(request);
            timings.put("fixtureServerVerifyMs", elapsedMs(serverVerifyStart));
            long toastStart = System.nanoTime();
            try {
                client.postData("/toasts/clear", new JsonObject(), 10_000L);
                client.postData("/hud/vignette/settle", new JsonObject(), 10_000L);
            } catch (RuntimeException e) {
                throw new StepFailure("Fixture HUD settle failed: " + e.getMessage(), null, null, null);
            }
            timings.put("fixtureToastClearMs", elapsedMs(toastStart));
            long clientVerifyStart = System.nanoTime();
            verifyClientState(request);
            timings.put("fixtureClientVerifyMs", elapsedMs(clientVerifyStart));
        }
        long reportStart = System.nanoTime();
        writeFixtureReport(artifactsDir, request);
        timings.put("fixtureReportMs", elapsedMs(reportStart));
    }

    private void createWorldViaUi(Map<String, Long> timings) {
        long uiStart = System.nanoTime();
        WorldFixture.Generation generation = fixture.generation();
        if (generation == null) {
            throw new StepFailure("Fixture source=new requires generation", null, null, null);
        }
        JsonObject title = new JsonObject();
        title.addProperty("screen", "TitleScreen");
        title.add("overlay", JsonNull.INSTANCE);
        title.addProperty("titleFadeComplete", true);
        waitForClientState(title, 60_000L, "title screen");
        clickLabelKey("menu.singleplayer", 10_000L);
        waitForScreen("CreateWorldScreen", 15_000L);
        setTextByLabelKey("selectWorld.enterName", "text_input", fixture.worldName(), 10_000L);
        setCycleByPrefix("Game Mode:", generation.gameMode().uiLabel(), 10_000L);
        if (!generation.gameMode().hardcore()) {
            setCycleByPrefix("Difficulty:", generation.difficulty().uiLabel(), 10_000L);
        }
        setCycleByPrefix("Allow Commands:", generation.allowCheats() ? "ON" : "OFF", 10_000L);
        clickLabelKey("createWorld.tab.world.title", 10_000L);
        waitForTextInput("selectWorld.enterSeed", 10_000L);
        setCycleByPrefix("World Type:", generation.worldType().uiLabel(), 10_000L);
        if (generation.worldType().needsFlatCustomize()) {
            clickLabelKey("selectWorld.customizeType", 10_000L);
            waitForScreen("CreateFlatWorldScreen", 10_000L);
            clickLabelKey("createWorld.customize.presets", 10_000L);
            waitForScreen("PresetFlatWorldScreen", 10_000L);
            setTextByLabelKey("createWorld.customize.presets.share", "text_input", "1*minecraft:air;minecraft:the_void", 10_000L);
            clickLabelKey("createWorld.customize.presets.select", 10_000L);
            waitForScreen("CreateFlatWorldScreen", 10_000L);
            clickLabelKey("gui.done", 10_000L);
            waitForScreen("CreateWorldScreen", 10_000L);
            waitForTextInput("selectWorld.enterSeed", 10_000L);
        }
        setTextByLabelKey("selectWorld.enterSeed", "text_input", Long.toString(generation.seed()), 10_000L);
        setCycleByPath("screen/8", generation.structures() ? "ON" : "OFF", 10_000L);
        setCycleByPath("screen/10", generation.bonusChest() ? "ON" : "OFF", 10_000L);
        clickLabelKey("selectWorld.create", 15_000L);
        timings.put("fixtureUiAutomationMs", elapsedMs(uiStart));
        long worldStart = System.nanoTime();
        waitForWorldState(120_000L);
        timings.put("fixtureWorldReadyMs", elapsedMs(worldStart));
    }

    private void waitForWorldState(long timeoutMs) {
        JsonObject expected = new JsonObject();
        expected.addProperty("inWorld", true);
        expected.addProperty("integratedServer", serverMode != Scenario.ServerMode.DEDICATED);
        expected.add("screen", JsonNull.INSTANCE);
        expected.add("overlay", JsonNull.INSTANCE);
        waitForClientState(expected, timeoutMs, "world");
    }

    private void waitForServerReady(Map<String, Long> timings) {
        boolean dedicated = serverMode == Scenario.ServerMode.DEDICATED;
        Path latestLog = dedicated
                ? profile.serverGameDir().resolve("logs/latest.log")
                : profile.clientGameDir().resolve("logs/latest.log");
        Path gradleLog = dedicated ? profile.serverGradleLog() : profile.clientGradleLog();
        Process process = dedicated ? serverProcess : clientProcess;
        long bridgeStart = System.nanoTime();
        try {
            server.waitReady(options.startupTimeoutMs(), process, latestLog, gradleLog);
        } catch (RuntimeException e) {
            throw new StepFailure("Server bridge startup failed: " + e.getMessage(), null, null, null);
        }
        timings.put("fixtureServerBridgeWaitMs", elapsedMs(bridgeStart));
        long playerStart = System.nanoTime();
        ConditionPoller.await("server player", 30_000L, () -> {
            try {
                JsonObject state = server.getState();
                JsonArray players = state.getAsJsonArray("players");
                return players != null && !players.isEmpty();
            } catch (RuntimeException e) {
                return false;
            }
        });
        timings.put("fixturePlayerWaitMs", elapsedMs(playerStart));
    }

    private JsonObject buildApplyRequest() {
        JsonObject request = new JsonObject();
        WorldFixture.Runtime runtime = fixture.runtime();
        WorldFixture.Generation generation = fixture.generation();
        if (runtime != null && !runtime.gamerules().isEmpty()) {
            JsonObject rules = new JsonObject();
            for (Map.Entry<String, String> entry : runtime.gamerules().entrySet()) {
                rules.addProperty(entry.getKey(), entry.getValue());
            }
            request.add("gamerules", rules);
        }
        if (runtime != null && !runtime.commands().isEmpty()) {
            JsonArray commands = new JsonArray();
            for (String command : runtime.commands()) {
                commands.add(command);
            }
            request.add("commands", commands);
        }
        String difficulty = runtime != null && runtime.difficulty() != null
                ? runtime.difficulty().serializedName()
                : generation == null ? null : generation.difficulty().serializedName();
        if (difficulty != null) {
            request.addProperty("difficulty", difficulty);
        }
        Boolean allowCommands = runtime != null && runtime.allowCommands() != null
                ? runtime.allowCommands()
                : generation == null ? null : generation.allowCheats();
        if (allowCommands != null) {
            request.addProperty("allowCommands", allowCommands);
        }
        String defaultGameMode = runtime != null && runtime.defaultGameMode() != null
                ? runtime.defaultGameMode().serializedName()
                : generation == null ? null : generation.gameMode().gameTypeName();
        if (defaultGameMode != null) {
            request.addProperty("defaultGameMode", defaultGameMode);
        }
        if (runtime != null) {
            if (runtime.time() != null) {
                request.addProperty("time", runtime.time());
            }
            if (runtime.weather() != null) {
                request.addProperty("weather", runtime.weather().commandName());
            }
            if (runtime.spawnPoint() != null) {
                WorldFixture.SpawnPoint spawn = runtime.spawnPoint();
                JsonObject spawnObject = new JsonObject();
                spawnObject.addProperty("x", spawn.x());
                spawnObject.addProperty("y", spawn.y());
                spawnObject.addProperty("z", spawn.z());
                spawnObject.addProperty("yaw", spawn.yaw());
                spawnObject.addProperty("pitch", spawn.pitch());
                request.add("spawnPoint", spawnObject);
            }
            if (runtime.tickFreeze() != null) {
                request.addProperty("tickFreeze", runtime.tickFreeze());
            }
        }
        JsonObject player = new JsonObject();
        boolean hasPlayer = false;
        WorldFixture.PlayerOptions playerOptions = runtime == null ? null : runtime.player();
        if (playerOptions != null) {
            hasPlayer = true;
            if (playerOptions.x() != null) {
                JsonObject position = new JsonObject();
                position.addProperty("x", playerOptions.x());
                position.addProperty("y", playerOptions.y());
                position.addProperty("z", playerOptions.z());
                player.add("position", position);
            }
            if (playerOptions.yaw() != null) {
                JsonObject rotation = new JsonObject();
                rotation.addProperty("yaw", playerOptions.yaw());
                rotation.addProperty("pitch", playerOptions.pitch());
                player.add("rotation", rotation);
            }
            if (playerOptions.gameMode() != null) {
                player.addProperty("gameMode", playerOptions.gameMode().serializedName());
            }
            if (playerOptions.health() != null) {
                player.addProperty("health", playerOptions.health());
            }
            if (playerOptions.food() != null) {
                player.addProperty("food", playerOptions.food());
            }
            if (playerOptions.saturation() != null) {
                player.addProperty("saturation", playerOptions.saturation());
            }
            if (playerOptions.inventory() != null) {
                JsonObject inventory = new JsonObject();
                for (Map.Entry<String, String> entry : playerOptions.inventory().entrySet()) {
                    inventory.addProperty(entry.getKey(), entry.getValue());
                }
                player.add("inventory", inventory);
            }
            if (playerOptions.selectedSlot() != null) {
                player.addProperty("selectedSlot", playerOptions.selectedSlot());
            }
            if (playerOptions.clearInventory() != null) {
                player.addProperty("clearInventory", playerOptions.clearInventory());
            }
        }
        if (generation != null && (playerOptions == null || playerOptions.gameMode() == null)) {
            player.addProperty("gameMode", generation.gameMode().gameTypeName());
            hasPlayer = true;
        }
        if (hasPlayer) {
            request.add("player", player);
        }
        return request;
    }

    private void verifyServerState(JsonObject request) {
        JsonObject expected = new JsonObject();
        WorldFixture.Generation generation = fixture.generation();
        if (generation != null) {
            expected.addProperty("seed", generation.seed());
            expected.addProperty("generateStructures", generation.structures());
            expected.addProperty("bonusChest", generation.bonusChest());
            expected.addProperty("hardcore", generation.gameMode().hardcore());
        }
        if (request.has("difficulty")) {
            String difficulty = generation != null && generation.gameMode().hardcore()
                    ? "hard"
                    : request.get("difficulty").getAsString();
            expected.addProperty("difficulty", difficulty);
        }
        if (request.has("allowCommands")) {
            expected.addProperty("allowCommands", request.get("allowCommands").getAsBoolean());
        }
        if (request.has("defaultGameMode")) {
            expected.addProperty("defaultGameMode", request.get("defaultGameMode").getAsString());
        }
        if (request.has("tickFreeze")) {
            expected.addProperty("tickFrozen", request.get("tickFreeze").getAsBoolean());
        }
        if (request.has("gamerules")) {
            expected.add("gameRules", request.getAsJsonObject("gamerules").deepCopy());
        }
        if (request.has("spawnPoint")) {
            expected.add("spawnPoint", request.getAsJsonObject("spawnPoint").deepCopy());
        }
        if (request.has("player")) {
            JsonObject player = request.getAsJsonObject("player");
            JsonObject expectedPlayer = new JsonObject();
            if (player.has("position")) {
                JsonObject position = player.getAsJsonObject("position");
                expectedPlayer.addProperty("x", position.get("x").getAsDouble());
                expectedPlayer.addProperty("y", position.get("y").getAsDouble());
                expectedPlayer.addProperty("z", position.get("z").getAsDouble());
            }
            if (player.has("rotation")) {
                JsonObject rotation = player.getAsJsonObject("rotation");
                expectedPlayer.addProperty("yaw", rotation.get("yaw").getAsFloat());
                expectedPlayer.addProperty("pitch", rotation.get("pitch").getAsFloat());
            }
            for (String field : List.of("gameMode", "health", "food", "saturation", "selectedSlot")) {
                if (player.has(field)) {
                    expectedPlayer.add(field, player.get(field).deepCopy());
                }
            }
            if (player.has("inventory")) {
                JsonObject expectedInventory = new JsonObject();
                for (Map.Entry<String, JsonElement> entry : player.getAsJsonObject("inventory").entrySet()) {
                    expectedInventory.addProperty(entry.getKey(), canonicalItem(entry.getValue().getAsString()));
                }
                expectedPlayer.add("inventory", expectedInventory);
            }
            JsonArray players = new JsonArray();
            players.add(expectedPlayer);
            expected.add("players", players);
        }
        awaitServerState(expected, 30_000L);
    }

    private void awaitServerState(JsonObject expected, long timeoutMs) {
        JsonObject[] last = new JsonObject[1];
        try {
            ConditionPoller.await("fixture server state", timeoutMs, () -> {
                try {
                    JsonObject actual = server.getState();
                    last[0] = actual;
                    return JsonMatcher.matches(expected, actual);
                } catch (RuntimeException e) {
                    return false;
                }
            });
        } catch (StepFailure failure) {
            throw new StepFailure("Fixture server state did not match: expected=" + expected + " actual=" + last[0], null, null, null);
        }
    }

    private void verifyClientState(JsonObject request) {
        JsonObject expected = new JsonObject();
        expected.addProperty("inWorld", true);
        expected.addProperty("integratedServer", serverMode != Scenario.ServerMode.DEDICATED);
        expected.add("screen", JsonNull.INSTANCE);
        expected.add("overlay", JsonNull.INSTANCE);
        expected.addProperty("chunksLoaded", true);
        expected.addProperty("sectionQueueEmpty", true);
        expected.addProperty("playerSectionCompiled", true);
        expected.addProperty("firstPersonSettled", true);
        expected.addProperty("notificationsClear", true);
        if (request.has("player")) {
            JsonObject player = request.getAsJsonObject("player");
            if (player.has("position")) {
                JsonObject position = player.getAsJsonObject("position");
                expected.addProperty("playerX", position.get("x").getAsDouble());
                expected.addProperty("playerY", position.get("y").getAsDouble());
                expected.addProperty("playerZ", position.get("z").getAsDouble());
            }
            if (player.has("rotation")) {
                JsonObject rotation = player.getAsJsonObject("rotation");
                expected.addProperty("yaw", rotation.get("yaw").getAsFloat());
                expected.addProperty("pitch", rotation.get("pitch").getAsFloat());
            }
        }
        awaitClientState(expected, 30_000L);
    }

    private void awaitClientState(JsonObject expected, long timeoutMs) {
        JsonObject[] last = new JsonObject[1];
        try {
            ConditionPoller.await("fixture client state", timeoutMs, () -> {
                try {
                    JsonObject actual = client.getState();
                    last[0] = actual;
                    return JsonMatcher.matches(expected, actual);
                } catch (RuntimeException e) {
                    return false;
                }
            });
        } catch (StepFailure failure) {
            throw new StepFailure("Fixture client state did not match: expected=" + expected + " actual=" + last[0], null, null, null);
        }
    }

    private void waitForClientState(JsonObject expected, long timeoutMs, String description) {
        try {
            ConditionPoller.await(description, timeoutMs, () -> {
                try {
                    return JsonMatcher.matches(expected, client.getState());
                } catch (RuntimeException e) {
                    return false;
                }
            });
        } catch (StepFailure failure) {
            throw new StepFailure("Timed out waiting for " + description + ": expected=" + expected, null, null, null);
        }
    }

    private void waitForScreen(String screen, long timeoutMs) {
        JsonObject expected = new JsonObject();
        expected.addProperty("screen", screen);
        waitForClientState(expected, timeoutMs, "screen " + screen);
    }

    private JsonObject waitForTextInput(String labelKey, long timeoutMs) {
        return findNode(node -> "text_input".equals(string(node, "kind")) && labelKey.equals(string(node, "labelKey")), "text input " + labelKey, timeoutMs);
    }

    private void clickLabelKey(String labelKey, long timeoutMs) {
        JsonObject node = findNode(candidate -> !"screen".equals(string(candidate, "path")) && labelKey.equals(string(candidate, "labelKey")), "element " + labelKey, timeoutMs);
        clickNode(node);
    }

    private void setTextByLabelKey(String labelKey, String kind, String text, long timeoutMs) {
        JsonObject node = findNode(candidate -> kind.equals(string(candidate, "kind")) && labelKey.equals(string(candidate, "labelKey")), "text input " + labelKey, timeoutMs);
        setTextNode(node, text);
    }

    private void setCycleByPrefix(String prefix, String desired, long timeoutMs) {
        long deadline = System.nanoTime() + timeoutMs * 1_000_000L;
        String lastLabel = null;
        while (System.nanoTime() < deadline) {
            JsonObject node = findNode(candidate -> "CycleButton".equals(string(candidate, "type")) && labelStartsWith(string(candidate, "label"), prefix), "cycle button " + prefix, 5_000L);
            lastLabel = string(node, "label");
            if (lastLabel != null && lastLabel.contains(desired)) {
                return;
            }
            clickNode(node);
            sleep(150L);
        }
        throw new StepFailure("Timed out setting cycle button '" + prefix + "' to '" + desired + "', last label=" + lastLabel, null, null, null);
    }

    private void setCycleByPath(String path, String desired, long timeoutMs) {
        long deadline = System.nanoTime() + timeoutMs * 1_000_000L;
        String lastLabel = null;
        while (System.nanoTime() < deadline) {
            JsonObject node = findNode(candidate -> path.equals(string(candidate, "path")), "cycle button " + path, 5_000L);
            lastLabel = string(node, "label");
            if (desired.equals(lastLabel)) {
                return;
            }
            clickNode(node);
            sleep(150L);
        }
        throw new StepFailure("Timed out setting cycle button at " + path + " to '" + desired + "', last label=" + lastLabel, null, null, null);
    }

    private void clickNode(JsonObject node) {
        String path = string(node, "path");
        JsonObject request = new JsonObject();
        request.addProperty("path", path);
        client.postData("/click", request, 10_000L);
    }

    private void setTextNode(JsonObject node, String text) {
        String path = string(node, "path");
        JsonObject request = new JsonObject();
        request.addProperty("path", path);
        request.addProperty("text", text);
        client.postData("/text", request, 10_000L);
    }

    private JsonObject findNode(Predicate<JsonObject> predicate, String description, long timeoutMs) {
        JsonObject[] found = new JsonObject[1];
        try {
            ConditionPoller.await(description, timeoutMs, () -> {
                try {
                    JsonObject screen = client.getScreen();
                    JsonElement rootElement = screen.get("root");
                    if (rootElement == null || !rootElement.isJsonObject()) {
                        return false;
                    }
                    List<JsonObject> matches = new ArrayList<>();
                    collectMatches(rootElement.getAsJsonObject(), predicate, matches);
                    if (matches.size() > 1) {
                        throw new StepFailure("Ambiguous element for " + description + ": " + matches.size() + " matches", null, null, null);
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
        } catch (StepFailure failure) {
            if (failure.getMessage() != null && failure.getMessage().startsWith("Ambiguous element")) {
                throw failure;
            }
            throw new StepFailure("Timed out waiting for " + description, null, null, null);
        }
        return found[0];
    }

    private static void collectMatches(JsonObject node, Predicate<JsonObject> predicate, List<JsonObject> matches) {
        if (predicate.test(node)) {
            matches.add(node);
        }
        JsonElement children = node.get("children");
        if (children != null && children.isJsonArray()) {
            for (JsonElement child : children.getAsJsonArray()) {
                if (child.isJsonObject()) {
                    collectMatches(child.getAsJsonObject(), predicate, matches);
                }
            }
        }
    }

    private static boolean labelStartsWith(String label, String prefix) {
        return label != null && label.startsWith(prefix);
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new StepFailure("Interrupted while waiting for fixture UI", null, null, null);
        }
    }

    private void writeFixtureReport(Path artifactsDir, JsonObject request) {
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("runId", options.runId());
        report.put("serverMode", serverMode == Scenario.ServerMode.DEDICATED ? "dedicated" : "integrated");
        report.put("fixture", fixture);
        report.put("applyRequest", request);
        try {
            report.put("serverState", server.getState());
            report.put("clientState", client.getState());
        } catch (RuntimeException e) {
            throw new StepFailure("Could not read fixture state for report: " + e.getMessage(), null, null, null);
        }
        try {
            String json = ReportSanitizer.sanitize(PRETTY.toJson(report), options.repoRoot());
            Files.writeString(artifactsDir.resolve("fixture.json"), json + System.lineSeparator(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new StepFailure("Could not write fixture report: " + e.getMessage(), null, null, null);
        }
    }

    private static long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000L;
    }

    private static String canonicalItem(String item) {
        String[] parts = item.trim().split("\\s+");
        return parts.length == 2 && parts[1].equals("1") ? parts[0] : item.trim();
    }

    private static String string(JsonObject object, String name) {
        JsonElement element = object.get(name);
        return element == null || element.isJsonNull() ? null : element.getAsString();
    }
}
