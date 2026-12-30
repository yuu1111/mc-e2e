package dev.mce2e.runner.fixture;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import dev.mce2e.runner.execution.ConditionPoller;
import dev.mce2e.runner.execution.JsonMatcher;
import dev.mce2e.runner.execution.StepFailure;
import dev.mce2e.runner.report.ReportSanitizer;
import dev.mce2e.runner.runtime.BridgeClient;
import dev.mce2e.runner.runtime.GameRuntime;
import dev.mce2e.runner.runtime.ProfileManager;
import dev.mce2e.runner.runtime.RunnerOptions;
import dev.mce2e.scenario.Scenario;
import dev.mce2e.scenario.fixture.WorldFixture;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class FixtureSetup {
    private static final Gson PRETTY = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final BridgeClient client;
    private final BridgeClient server;
    private final ProfileManager.PreparedProfile profile;
    private final RunnerOptions options;
    private final WorldFixture fixture;
    private final Process clientProcess;
    private final Process serverProcess;
    private final Scenario.ServerMode serverMode;

    public FixtureSetup(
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

    public void setup(Path artifactsDir, Map<String, Long> timings) {
        boolean create = fixture.source() == WorldFixture.Source.NEW;
        if (serverMode == Scenario.ServerMode.DEDICATED) {
            if (!GameRuntime.selected().nativeQuickPlay()) {
                long start = System.nanoTime();
                waitForTitle();
                JsonObject request = new JsonObject();
                try {
                    request.addProperty("port", DedicatedServerManager.gamePort(server));
                } catch (IOException e) {
                    throw new StepFailure(e.getMessage(), null, null, null);
                }
                client.postData("/world/join", request, 30_000L);
                timings.put("fixtureWorldJoinMs", elapsedMs(start));
            }
        } else if (create || !GameRuntime.selected().nativeQuickPlay()) {
            long start = System.nanoTime();
            startWorld(create);
            timings.put(create ? "fixtureWorldCreateMs" : "fixtureWorldOpenMs", elapsedMs(start));
        }
        long worldStart = System.nanoTime();
        waitForWorldState(120_000L);
        timings.put("fixtureWorldReadyMs", elapsedMs(worldStart));
        long serverStart = System.nanoTime();
        waitForServerReady(timings);
        timings.put("fixtureServerReadyMs", elapsedMs(serverStart));
        JsonObject packs = new JsonObject();
        if (fixture.runtime() != null) {
            verifyPacks(packs, "dataPacks", server, fixture.runtime().dataPacks());
            verifyPacks(packs, "resourcePacks", client, fixture.runtime().resourcePacks());
        }
        JsonObject request = buildApplyRequest(fixture.runtime(), fixture.generation());
        JsonObject hudCalls = new JsonObject();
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
            if (fixture.hudStabilize()) {
                long toastStart = System.nanoTime();
                try {
                    for (String path : List.of("/toasts/clear", "/hud/vignette/settle")) {
                        hudCalls.add(path, client.postData(path, new JsonObject(), 10_000L));
                    }
                } catch (RuntimeException e) {
                    throw new StepFailure("Fixture HUD settle failed: " + e.getMessage(), null, null, null);
                }
                timings.put("fixtureToastClearMs", elapsedMs(toastStart));
            }
            long clientVerifyStart = System.nanoTime();
            verifyClientState(request);
            timings.put("fixtureClientVerifyMs", elapsedMs(clientVerifyStart));
        }
        long reportStart = System.nanoTime();
        writeFixtureReport(artifactsDir, request, hudCalls, packs);
        timings.put("fixtureReportMs", elapsedMs(reportStart));
    }

    private void waitForTitle() {
        JsonObject title = new JsonObject();
        title.addProperty("screen", "TitleScreen");
        title.add("overlay", JsonNull.INSTANCE);
        waitForClientState(title, 60_000L, "title screen");
    }

    private void startWorld(boolean create) {
        waitForTitle();
        JsonObject request = new JsonObject();
        request.addProperty("worldName", fixture.worldName());
        if (!create) {
            JsonObject response = client.postData("/world/open", request, 135_000L);
            if (!response.has("opened") || !response.get("opened").getAsBoolean()) {
                throw new StepFailure("Integrated world open failed", null, null, null);
            }
            return;
        }
        WorldFixture.Generation generation = fixture.generation();
        if (generation == null) {
            throw new StepFailure("Fixture source=new requires generation", null, null, null);
        }
        request.addProperty("seed", generation.seed());
        request.addProperty("worldType", generation.worldType().name());
        request.addProperty("gameMode", generation.gameMode().name());
        request.addProperty("difficulty", generation.difficulty().serializedName());
        request.addProperty("structures", generation.structures());
        request.addProperty("bonusChest", generation.bonusChest());
        request.addProperty("allowCheats", generation.allowCheats());
        if (fixture.runtime() != null && !fixture.runtime().dataPacks().isEmpty()) {
            request.add("dataPacks", PRETTY.toJsonTree(FixturePacks.ids(fixture.runtime().dataPacks())));
        }
        JsonObject response = client.postData("/world/create", request, 135_000L);
        if (!response.has("created") || !response.get("created").getAsBoolean()) {
            throw new StepFailure("Integrated world creation failed", null, null, null);
        }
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
            requireProcesses("server player");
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

    public static JsonObject buildApplyRequest(WorldFixture.Runtime runtime, WorldFixture.Generation generation) {
        JsonObject request = new JsonObject();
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

    private void requireProcesses(String description) {
        if (clientProcess != null && !clientProcess.isAlive()) {
            throw new BridgeClient.BridgeStartupException(client.exitMessage(clientProcess) + " while waiting for " + description);
        }
        if (serverProcess != null && !serverProcess.isAlive()) {
            throw new BridgeClient.BridgeStartupException(server.exitMessage(serverProcess) + " while waiting for " + description);
        }
    }

    private void waitForClientState(JsonObject expected, long timeoutMs, String description) {
        try {
            ConditionPoller.await(description, timeoutMs, () -> {
                requireProcesses(description);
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

    private static void verifyPacks(JsonObject packs, String key, BridgeClient bridge, List<String> paths) {
        if (paths.isEmpty()) {
            return;
        }
        JsonArray loaded = bridge.getData("/packs", 10_000L).getAsJsonArray("ids");
        for (String id : FixturePacks.ids(paths)) {
            if (loaded == null || !loaded.contains(new com.google.gson.JsonPrimitive(id))) {
                throw new StepFailure("Fixture " + key + " not loaded: " + id + "; loaded=" + loaded, null, null, null);
            }
        }
        packs.add(key, loaded);
    }

    private void writeFixtureReport(Path artifactsDir, JsonObject request, JsonObject hudCalls, JsonObject packs) {
        Map<String, Object> report = new LinkedHashMap<>();
        if (!packs.isEmpty()) {
            report.put("loadedPacks", packs);
        }
        report.put("runId", options.runId());
        report.put("serverMode", serverMode == Scenario.ServerMode.DEDICATED ? "dedicated" : "integrated");
        report.put("fixture", fixture);
        report.put("applyRequest", request);
        report.put("hudCalls", hudCalls);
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
}
