package dev.mce2e.runner.drive;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mce2e.protocol.http.BinaryResponse;
import dev.mce2e.protocol.http.BridgeHttpServer;
import dev.mce2e.protocol.http.BridgeSettings;
import dev.mce2e.runner.runtime.BridgeClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DriveActionsTest {
    @TempDir Path root;
    private BridgeHttpServer client;
    private BridgeHttpServer server;

    private BridgeHttpServer bridge(String side) {
        var settings = new BridgeSettings(side, 0, "test-token", root.resolve(side + ".json"));
        return new BridgeHttpServer(settings, "fake_mod", "0.0.1");
    }

    private BridgeClient start(BridgeHttpServer bridge, String side) throws Exception {
        return new BridgeClient(root.resolve(side + ".json"), side, bridge.start(), "test-token");
    }

    @AfterEach
    void stop() {
        if (client != null) client.stop();
        if (server != null) server.stop();
    }

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    @Test
    void waitsForBothStatesAndReturnsTheMatchingObservations() throws Exception {
        client = bridge("client");
        server = bridge("server");
        AtomicInteger ticks = new AtomicInteger();
        client.register("GET", "/state", request -> Map.of("inWorld", true, "yaw", 90));
        server.register("GET", "/state", request -> Map.of("tickFrozen", ticks.incrementAndGet() > 1));
        var conditions = json("{client:{inWorld:true},server:{tickFrozen:true},timeoutMs:3000}");
        var result = DriveActions.execute("wait", conditions, start(client, "client"), start(server, "server"), root);
        assertEquals(json("{client:{inWorld:true,yaw:90},server:{tickFrozen:true}}"), result);
    }

    @Test
    void scanDoesNotPublishCountsIfPagesAreTruncatedOrStale() throws Exception {
        client = bridge("client");
        var frame = json("{screen:Chest,drawTruncated:false,elements:[{kind:text,page:1,pages:2},{kind:item}]}");
        var clicks = new AtomicInteger();
        client.register("POST", "/infer", request -> {
            if (request.isEmpty()) return frame;
            clicks.incrementAndGet();
            return Map.of("success", true);
        });
        client.register("POST", "/waitFrames", request -> Map.of("success", true, "frames", 2));
        var bridge = start(client, "client");
        assertThrows(java.io.IOException.class, () -> PageScan.count(bridge, "test:next", 3000));
        assertEquals(1, clicks.get());
        frame.addProperty("drawTruncated", true);
        assertThrows(java.io.IOException.class, () -> PageScan.count(bridge, "test:next", 3000));
        assertEquals(1, clicks.get());
    }

    @Test
    void interruptedFrameWaitRejectsEvenAnOtherwiseCompleteScan() throws Exception {
        client = bridge("client");
        var page = new AtomicInteger(1);
        client.register("POST", "/infer", request -> {
            if (request.isEmpty()) return json("{screen:Chest,drawTruncated:false,elements:[{kind:text,page:"
                    + page.get() + ",pages:2},{kind:item}]}");
            page.incrementAndGet();
            return Map.of("success", true);
        });
        client.register("POST", "/waitFrames", request -> Map.of("success", false, "reason", "interrupted"));
        var bridge = start(client, "client");
        var error = assertThrows(java.io.IOException.class, () -> PageScan.count(bridge, "test:next", 3000));
        assertEquals("Page wait: interrupted", error.getMessage());
    }

    @Test
    void frameWaitUsesTheFrameEndpointWithoutStatePolling() throws Exception {
        client = bridge("client");
        client.register("POST", "/waitFrames", request -> request);
        var result = DriveActions.execute("wait", json("{frames:4,timeoutMs:1500}"), start(client, "client"), null, root);
        assertEquals(json("{frames:4,timeoutMs:1500}"), result);
    }

    @Test
    void appliesRuntimeWithoutGenerationDefaultsOrWorldCreation() throws Exception {
        Files.writeString(root.resolve("world.json"), """
                {"source":"new","worldName":"sample",
                 "generation":{"seed":1,"worldType":"normal","gameMode":"survival","structures":true,
                               "bonusChest":false,"difficulty":"normal","allowCheats":true},
                 "runtime":{"time":6000,"gamerules":{"spawn_mobs":false}}}
                """);
        server = bridge("server");
        server.register("POST", "/fixture/apply", request -> request);
        var result = DriveActions.execute("fixture", json("{file:'world.json'}"), null, start(server, "server"), root);
        assertEquals(json("{time:6000,gamerules:{spawn_mobs:'false'}}"), result);
    }

    @Test
    void savesScreenshotRelativeToRootAndKeepsTheOutputPathLocal() throws Exception {
        client = bridge("client");
        byte[] png = {(byte) 137, 80, 78, 71, 13, 10, 26, 10};
        client.register("POST", "/screenshot", request -> {
            if (!request.equals(json("{settleFrames:2,freezePanorama:true}"))) throw new IllegalArgumentException();
            return new BinaryResponse(png, "image/png", Map.of());
        });
        var args = json("{out:'nested/view.png',settleFrames:2,freezePanorama:true}");
        var bridge = start(client, "client");
        DriveActions.execute("shot", args, bridge, null, root);
        assertThrows(java.nio.file.FileAlreadyExistsException.class,
                () -> DriveActions.execute("shot", args, bridge, null, root));
        assertArrayEquals(png, Files.readAllBytes(root.resolve("nested/view.png")));
    }

    @Test
    void shotForwardsPixelCoordinatesAndReturnsTheConfirmedCrop() throws Exception {
        client = bridge("client");
        var region = json("{x:12,y:9,width:42,height:20}");
        client.register("POST", "/screenshot", request -> {
            assertEquals(region, request.get("region"));
            assertEquals("world", request.get("stage").getAsString());
            return new BinaryResponse(new byte[]{1}, "image/png", Map.of("X-Mce2e-Stage", "world",
                    "X-Mce2e-Width", "42", "X-Mce2e-Height", "20", "X-Mce2e-Region-X", "12", "X-Mce2e-Region-Y", "9"));
        });
        var args = Drive.parse("shot", new String[]{"shot", "--region", "12,9,42,20", "--stage", "world", "--out", "crop.png"});
        var bridge = start(client, "client");
        var result = DriveActions.execute("shot", args, bridge, null, root);
        assertEquals(region, result.get("region"));
        assertEquals("world", result.get("stage").getAsString());
    }

    @Test
    void rejectsInvalidStageAndRegionBeforeCapture() {
        for (String invalid : new String[]{"stage:other", "region:{x:-1,y:0,width:1,height:1}",
                "region:{x:0,y:0,width:1.2,height:1}", "region:{x:1,y:2,width:0,height:3}",
                "region:{x:2147483647,y:0,width:1,height:1}", "region:{x:1,y:1,width:1}"}) {
            assertThrows(IllegalArgumentException.class, () -> DriveActions.execute("shot",
                    json("{out:'crop.png'," + invalid + "}"), null, null, root), invalid);
        }
    }

    @Test
    void rejectsConflictingTargetsAndUnexpectedArgumentsBeforeSendingInput() {
        Map.of("wait", "{frames:1,server:{}}",
                "click", "{label:'Done',path:'screen/0'}",
                "key", "{key:'w',ticks:3}",
                "dig", "{x:0.5,y:3,z:2}",
                "move", "{direction:'back',ticks:2,distancee:1}",
                "observe", "{target:'hand',entityId:1}",
                "shot", "{out:'not-a-png.txt'}",
                "command", "{command:'say hi',side:'client'}").forEach((verb, input) ->
                assertThrows(IllegalArgumentException.class,
                        () -> DriveActions.execute(verb, json(input), null, null, root), verb));
    }
}
