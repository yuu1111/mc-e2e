package dev.mce2e.runner.drive;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mce2e.protocol.http.BridgeHttpServer;
import dev.mce2e.protocol.http.BridgeSettings;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DriveTest {
    @TempDir Path root;
    private final List<BridgeHttpServer> servers = new ArrayList<>();

    private Path open(String id) throws Exception {
        return open(root.resolve("profile/drive/" + id + "/client"), id);
    }

    private Path open(Path directory, String id) throws Exception {
        Path game = Files.createDirectories(directory);
        Path file = game.resolve("mce2e-client.json");
        var server = new BridgeHttpServer(new BridgeSettings("client", 0, "private-test-value", file), "test", "1");
        server.register("GET", "/state", request -> Map.of("screen", id));
        for (String path : List.of("/infer", "/mouse", "/key", "/logs", "/events", "/goto", "/resize", "/frame")) {
            server.register("POST", path, request -> request);
        }
        server.register("POST", "/gameplay", request -> request.get("action").getAsString().equals("look")
                ? Map.of("success", false, "reason", "not_in_world") : request);
        server.start();
        servers.add(server);
        return game;
    }

    @AfterEach
    void close() {
        servers.forEach(BridgeHttpServer::stop);
    }

    private JsonObject run(int expected, String... args) {
        var argv = new ArrayList<>(List.of(args));
        argv.addAll(List.of("--json", "--repo-root", root.toString()));
        var bytes = new ByteArrayOutputStream();
        var stream = new PrintStream(bytes, true, StandardCharsets.UTF_8);
        int exit = Drive.run(argv.toArray(String[]::new), stream, stream);
        String output = bytes.toString(StandardCharsets.UTF_8);
        assertFalse(output.contains("private-test-value"));
        assertEquals(expected, exit, output);
        assertEquals(1, output.lines().count());
        var envelope = JsonParser.parseString(output).getAsJsonObject();
        assertEquals(exit == 0, envelope.get("ok").getAsBoolean());
        return envelope.getAsJsonObject(exit == 0 ? "data" : "error");
    }

    @Test
    void fabricStartRejectsConflictingLaunchesBeforeCreatingSessionAndLooksForFabricArguments() throws Exception {
        Files.createFile(root.resolve("settings.gradle"));
        Files.createDirectories(root.resolve("packages/loaders/fabric"));
        var invalid = run(2, "start", "--loader", "fabric", "--gradle-launch",
                "--production-client", root.resolve("settings.gradle").toString(), "--run-id", "session");
        assertTrue(invalid.get("message").getAsString().contains("--gradle-launch"));
        var integrated = run(2, "start", "--loader", "fabric", "--production-server",
                root.resolve("settings.gradle").toString(), "--run-id", "session");
        assertTrue(integrated.get("message").getAsString().contains("dedicated"));
        var conflict = run(2, "start", "--loader", "fabric", "--server", "dedicated", "--gradle-launch",
                "--production-server", root.resolve("settings.gradle").toString(), "--run-id", "session");
        assertTrue(conflict.get("message").getAsString().contains("--production-server"));
        assertFalse(Files.exists(root.resolve("profile/drive/session")));
        var missing = run(1, "start", "--loader", "fabric", "--run-id", "session");
        assertTrue(missing.get("message").getAsString().contains("client.args"));
    }

    @Test
    void displayOperationsValidateOptionsBeforeChangingTheClient() throws Exception {
        open("display");
        var resized = run(0, "resize", "--width", "3840", "--height", "2160", "--gui-scale", "4");
        assertEquals(3840, resized.get("width").getAsInt());
        assertEquals(4, resized.get("guiScale").getAsInt());
        run(2, "resize", "--width", "0", "--height", "900", "--gui-scale", "3");
        run(2, "frame", "--op", "step", "--auto-resume-ms", "1000");
        run(2, "frame", "--op", "pause", "--auto-resume-ms", "120001");
        var paused = run(0, "frame", "--op", "pause", "--auto-resume-ms", "2000");
        assertEquals(2000, paused.get("autoResumeMs").getAsInt());
        var fluid = run(0, "infer", "--material", "fluid", "--fluid", "mekanism:heavy_water");
        assertEquals("mekanism:heavy_water", fluid.get("fluid").getAsString());
    }

    @Test
    void drawSelectionRequiresAnExplicitTargetAndUnambiguousMode() throws Exception {
        open("draw");
        var hover = run(0, "infer", "--op", "hover", "--center", "--kind", "item",
                "--item", "minecraft:stick", "--index", "0");
        assertTrue(hover.get("center").getAsBoolean());
        assertEquals(0, hover.get("index").getAsInt());
        run(2, "infer", "--op", "click", "--kind", "sprite", "--all");
        run(2, "infer", "--center", "--op", "hover");
        run(2, "infer", "--index", "-1");
        run(2, "infer", "--op", "click", "--x", "1", "--y", "2", "--index", "99");
    }

    @Test
    void selectsOnlyALiveUnambiguousBridge() throws Exception {
        assertTrue(run(1, "state").has("message"));
        Path game = open("alpha");
        assertEquals("alpha", run(0, "state").get("screen").getAsString());
        open("beta");
        assertEquals(2, run(0, "list").getAsJsonArray("sessions").size());
        assertTrue(run(1, "state").get("message").getAsString().contains("Multiple"));
        assertEquals("beta", run(0, "state", "--run-id", "beta").get("screen").getAsString());
        assertEquals("alpha", run(0, "state", "--profile", game.toString()).get("screen").getAsString());
        run(2, "state", "--run-id", "beta", "--profile", game.toString());
    }

    @Test
    void fabricDevelopmentLaunchesAreIndependentSessions() throws Exception {
        Path base = root.resolve("packages/loaders/fabric/run");
        open(base.resolve("client"), "fabric");
        assertEquals("fabric", run(0, "state").get("screen").getAsString());
        Path game = Files.createDirectories(base.resolve("server"));
        var settings = new BridgeSettings("server", 0, "private-test-value", game.resolve("mce2e-server.json"));
        var server = new BridgeHttpServer(settings, "test", "1");
        server.register("GET", "/state", request -> Map.of("dedicated", true));
        server.start();
        servers.add(server);
        assertEquals(2, run(0, "list").getAsJsonArray("sessions").size());
        assertTrue(run(1, "state").get("message").getAsString().contains("Multiple"));
        assertTrue(run(0, "state", "--profile", "packages/loaders/fabric/run/server").get("dedicated").getAsBoolean());
    }

    @Test
    void rejectsIncorrectDiscoveryAndDoesNotExposeCredentials() throws Exception {
        Path file = open("alpha").resolve("mce2e-client.json");
        var discovery = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        discovery.addProperty("host", "other.invalid");
        Files.writeString(file, discovery.toString());
        run(1, "state");
        discovery.addProperty("host", "127.0.0.1");
        discovery.addProperty("token", "wrong");
        Files.writeString(file, discovery.toString());
        run(1, "state");
        Files.writeString(file, "private-test-value");
        assertTrue(run(0, "list").getAsJsonArray("sessions").isEmpty());
    }

    @Test
    void forwardsServerReadLimitsAndIndexedFieldsThroughTheIntegratedProfile() throws Exception {
        Path game = open("world");
        var settings = new BridgeSettings("server", 0, "private-test-value", game.resolve("mce2e-server.json"));
        var server = new BridgeHttpServer(settings, "test", "1");
        server.register("POST", "/read", request -> request);
        server.start();
        servers.add(server);
        var result = run(0, "read", "--target", "entity", "--entity", "minecraft:cow",
                "--max-bytes", "256", "--max-depth", "256", "--max-nodes", "1000000");
        assertEquals(JsonParser.parseString("{target:entity,entity:'minecraft:cow',maxBytes:256,maxDepth:256,maxNodes:1000000}"), result);
        var previous = run(0, "read", "--target", "player", "--fields", "Items.0,mod:key");
        assertEquals(JsonParser.parseString("['Items.0','mod:key']"), previous.get("fields"));
        run(2, "read", "--target", "world", "--max-bytes", "255");
        var byId = run(0, "read", "--target", "recipe", "--recipe", "minecraft:stick");
        assertEquals("minecraft:stick", byId.get("recipe").getAsString());
        run(2, "read", "--target", "recipe", "--recipe", "minecraft:stick", "--item", "minecraft:stick");
        var input = run(0, "read", "--target", "recipe", "--recipe", "minecraft:stick", "--input",
                "{\"width\":1,\"height\":1,\"stacks\":[null]}");
        assertTrue(input.getAsJsonObject("input").getAsJsonArray("stacks").get(0).isJsonNull());
        run(2, "read", "--target", "recipe", "--item", "minecraft:stick", "--input", "{}");
        run(2, "read", "--target", "recipe");
        run(2, "infer", "--op", "hover");
    }

    @Test
    void sendsOrderedDragPointsAndRejectsInvalidTimingOrPositions() throws Exception {
        open("gui");
        String points = "[{x:262,y:199},{x:301,y:199}]";
        var result = run(0, "mouse", "--mode", "drag", "--x", "223", "--y", "199", "--points", points, "--ticks", "200");
        assertEquals(JsonParser.parseString("{mode:drag,x:223,y:199,points:" + points + ",ticks:200,timeoutMs:30000}"), result);
        run(2, "mouse", "--mode", "drag", "--x", "223", "--y", "199", "--points", points, "--ticks", "201");
        run(2, "mouse", "--mode", "drag", "--points", points);
        run(2, "mouse", "--mode", "drag", "--x", "0", "--y", "0", "--points", "[{x:1}]");
        run(2, "mouse", "--mode", "drag", "--x", "0", "--y", "0", "--points", "[]");
        run(2, "mouse", "--mode", "click", "--points", points);
    }

    @Test
    void sendsTextToTheFocusedScreenAsAKeyPress() throws Exception {
        open("typing");
        String text = " 鉄 ore 🔍 ";
        var request = run(0, "key", "--key", "type", "--text", text);
        assertEquals("type", request.get("key").getAsString());
        assertEquals(text, request.get("text").getAsString());
        run(2, "key", "--key", "type", "--text", text, "--mode", "release");
        run(2, "key", "--key", "type");
        run(2, "key", "--key", "escape", "--text", text);
    }

    @Test
    void forwardsLongerInputsWithTheirTimeBudget() throws Exception {
        open("motion");
        assertEquals(400, run(0, "key", "--key", "shift", "--mode", "hold", "--ticks", "400").get("ticks").getAsInt());
        run(2, "key", "--key", "shift", "--mode", "hold", "--ticks", "401");
        var move = run(0, "move", "--direction", "forward", "--distance", "45.5", "--ticks", "400", "--timeout-ms", "45000");
        assertEquals(45000, move.get("timeoutMs").getAsInt());
        assertEquals(45.5, move.get("distance").getAsDouble());
        run(2, "move", "--direction", "forward", "--ticks", "401");
        run(2, "move", "--direction", "forward", "--distance", "0");
        assertEquals(30000, run(0, "dig", "--x", "0", "--y", "99", "--z", "1").get("timeoutMs").getAsInt());
        assertEquals(120000, run(0, "goto", "--x", "0", "--y", "99", "--z", "1", "--timeout-ms", "120000").get("timeoutMs").getAsInt());
        run(2, "goto", "--x", "0", "--y", "99", "--z", "1", "--timeout-ms", "120001");
    }

    @Test
    void forwardsRawLogsAndFullWidthEventCursors() throws Exception {
        open("observe");
        assertEquals(JsonParser.parseString("{raw:true,limit:4096}"), run(0, "logs", "--raw", "--limit", "4096"));
        run(2, "logs", "--limit", "4097");
        assertEquals(Long.MAX_VALUE, run(0, "events", "--after", Long.toString(Long.MAX_VALUE)).get("after").getAsLong());
        run(2, "events", "--after", "9223372036854775808");
        run(2, "events", "--after", "-1");
        run(2, "events", "--after", "0.5");
    }

    @Test
    void distinguishesRejectedActionsFromSyntaxErrors() throws Exception {
        open("title");
        assertEquals("not_in_world", run(1, "look", "--yaw", "-90", "--pitch", "0").get("message").getAsString());
        run(2, "look", "--yaw", "NaN");
        run(2, "start", "--run-id", "../bad");
        run(2, "state", "--run-id", "a", "--run-id", "b");
        run(2, "wait", "--client", "[]");
        run(2, "unknown");
    }

    @Test
    void skillDocumentsEveryRequiredVerb() {
        String text = run(0, "skill").get("skill").getAsString();
        var output = new ByteArrayOutputStream();
        try (var stream = new PrintStream(output, true, StandardCharsets.UTF_8)) {
            assertEquals(0, Drive.run(new String[]{"--help"}, stream, System.err));
        }
        assertEquals(text, output.toString(StandardCharsets.UTF_8));
        for (String name : ("skill start list state screen click text key mouse look move interact place dig attack "
                + "give teleport command wait shot logs bench fixture observe packs events goto semantic record inspect operate infer read pages frame resize stream quit stop").split(" ")) {
            assertTrue(text.contains("- `" + name + "` "), name);
        }
    }
}
