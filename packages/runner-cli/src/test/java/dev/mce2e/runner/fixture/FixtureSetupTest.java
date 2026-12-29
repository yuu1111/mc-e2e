package dev.mce2e.runner.fixture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mce2e.protocol.http.BridgeHttpServer;
import dev.mce2e.protocol.http.BridgeSettings;
import dev.mce2e.runner.runtime.BridgeClient;
import dev.mce2e.runner.runtime.ProfileManager;
import dev.mce2e.runner.runtime.RunnerOptions;
import dev.mce2e.scenario.Scenario;
import dev.mce2e.scenario.fixture.WorldFixture;
import dev.mce2e.scenario.fixture.WorldFixtureParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class FixtureSetupTest {
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void waitsForHudButOnlyMutatesItWhenEnabled(boolean enabled, @TempDir Path dir) throws Exception {
        WorldFixture fixture = WorldFixtureParser.parse("""
                {"source":"template","worldName":"world","template":"void",
                 "hudStabilize":%s,"runtime":{"tickFreeze":true}}
                """.formatted(enabled), "fixture");
        RunnerOptions options = new RunnerOptions(dir, dir.resolve("scenario.json"), dir.resolve("profile"),
                dir, "hud", null, false, 2000);
        var profile = ProfileManager.prepare(options.profileDir());
        Path discovery = dir.resolve("bridge.json");
        String token = BridgeSettings.generateToken();
        var bridge = new BridgeHttpServer(new BridgeSettings("client", 0, token, discovery), "test", "1");
        List<String> posts = new CopyOnWriteArrayList<>();
        AtomicInteger highlightTicks = new AtomicInteger();
        bridge.register("GET", "/state", request -> Map.of(
                "inWorld", true, "integratedServer", true, "players", List.of(Map.of()),
                "tickFrozen", true, "chunksLoaded", true, "sectionQueueEmpty", true,
                "playerSectionCompiled", true, "notificationsClear", true,
                "firstPersonSettled", highlightTicks.getAndDecrement() <= 0));
        bridge.register("POST", "/fixture/apply", request -> {
            posts.add("/fixture/apply");
            highlightTicks.set(3);
            return Map.of();
        });
        for (String path : List.of("/toasts/clear", "/hud/vignette/settle")) {
            bridge.register("POST", path, request -> {
                posts.add(path);
                return Map.of("response", path);
            });
        }
        try {
            BridgeClient client = new BridgeClient(discovery, "client", bridge.start(), token);
            new FixtureSetup(client, client, profile, options, fixture, null, null, Scenario.ServerMode.INTEGRATED)
                    .setup(dir, new HashMap<>());
        } finally {
            bridge.stop();
        }
        assertEquals(enabled ? List.of("/fixture/apply", "/toasts/clear", "/hud/vignette/settle")
                : List.of("/fixture/apply"), posts);
        JsonObject report = JsonParser.parseString(Files.readString(dir.resolve("fixture.json"))).getAsJsonObject();
        assertTrue(report.getAsJsonObject("clientState").get("firstPersonSettled").getAsBoolean());
        JsonObject calls = report.getAsJsonObject("hudCalls");
        assertEquals(enabled ? 2 : 0, calls.size());
        if (enabled) {
            assertEquals("/toasts/clear", calls.getAsJsonObject("/toasts/clear").get("response").getAsString());
            assertEquals("/hud/vignette/settle", calls.getAsJsonObject("/hud/vignette/settle").get("response").getAsString());
        }
    }
}
