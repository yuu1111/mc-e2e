package dev.mce2e.server.read;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import dev.mce2e.protocol.http.BridgeException;
import dev.mce2e.protocol.http.BridgeHttpServer;
import dev.mce2e.protocol.http.BridgeSettings;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NbtProjectionTest {
    private static NbtProjection projection(String request) {
        return new NbtProjection(JsonParser.parseString(request).getAsJsonObject());
    }

    @Test
    void readsCustomKeysAndArraysWithoutAFieldSelection() {
        var root = new CompoundTag();
        root.putString("mod:表示名", "機械 🌋");
        root.putString("session_token", "synthetic-test-value");
        root.putByteArray("bytes", new byte[]{1, -2});
        root.putIntArray("ints", new int[]{3, 4});
        root.putLongArray("longs", new long[]{Long.MAX_VALUE});
        root.putFloat("invalid", Float.NaN);
        root.putDouble("infinite", Double.POSITIVE_INFINITY);
        var projection = projection("{fields:[other]}");
        var result = projection.project(root);
        assertEquals(Map.of("mod:表示名", "機械 🌋", "bytes", List.of((byte) 1, (byte) -2),
                "session_token", "synthetic-test-value",
                "ints", List.of(3, 4), "longs", List.of(Long.MAX_VALUE),
                "invalid", "NaN", "infinite", "Infinity"), result);
        assertEquals(false, projection.success(result).get("truncated"));
    }

    @Test
    void indexedFieldSelectionAndListSizesDoNotLimitReads() {
        var root = new CompoundTag();
        root.putIntArray("", new int[200]);
        var projection = projection("{fields:[" + "x,".repeat(40) + "y]}");
        var state = projection.project(root);
        assertEquals(200, ((List<?>) state.get("")).size());
        assertEquals(false, projection.success(state).get("truncated"));
    }

    @Test
    void cyclesAreNotConfusedWithSharedValues() {
        var root = new CompoundTag();
        var shared = new CompoundTag();
        shared.putInt("count", 1);
        root.put("slot", root);
        root.put("left", shared);
        root.put("right", shared);
        var projection = projection("{}");
        var state = projection.project(root);
        assertEquals(Map.of("left", Map.of("count", 1), "right", Map.of("count", 1)), state);
        assertEquals(List.of("cycle"), projection.success(state).get("truncationReasons"));
    }

    @Test
    void depthAndNodesAlsoBoundListsAndPrimitiveArrays() {
        var list = new ListTag();
        var nested = new CompoundTag();
        nested.putInt("leaf", 1);
        list.add(nested);
        var root = new CompoundTag();
        root.put("list", list);
        var depth = projection("{maxDepth:2}");
        var result = depth.project(root);
        assertEquals(Map.of("list", List.of(Map.of())), result);
        assertEquals(List.of("maxDepth"), depth.success(result).get("truncationReasons"));
        var wide = new CompoundTag();
        wide.putIntArray("values", new int[]{1, 2, 3});
        var nodes = projection("{maxNodes:3}");
        var partial = nodes.project(wide);
        assertEquals(Map.of("values", List.of(1, 2)), partial);
        assertEquals(List.of("maxNodes"), nodes.success(partial).get("truncationReasons"));
        var exact = projection("{maxNodes:4}");
        assertEquals(false, exact.success(exact.project(wide)).get("truncated"));
    }

    @Test
    void invalidLimitsAreNotSilentlyRoundedOrClamped() {
        for (String request : List.of("{maxNodes:0}", "{maxDepth:257}", "{maxNodes:1000001}",
                "{maxBytes:255}", "{maxBytes:67108865}", "{maxDepth:1.1}", "{maxDepth:'1'}")) {
            assertThrows(BridgeException.class, () -> projection(request), request);
        }
    }

    @Test
    void actualBridgeResponseFitsUtf8BudgetIncludingEnvelopeAndEscapes(@TempDir Path temp) throws Exception {
        var settings = new BridgeSettings("server", 0, BridgeSettings.generateToken(), temp.resolve("bridge.json"));
        var bridge = new BridgeHttpServer(settings, "test", "1");
        var root = new CompoundTag();
        for (int i = 0; i < 100; i++) root.putString("名" + i, "🌋\n\"\\日\u2028");
        bridge.register("POST", "/read", request -> {
            var p = new NbtProjection(request);
            return p.success(Map.of("nbt", p.project(root), "dimension", "minecraft:overworld"));
        });
        try (var client = HttpClient.newHttpClient()) {
            var url = URI.create("http://127.0.0.1:" + bridge.start() + "/read");
            for (int budget : List.of(256, 512, 1024)) {
                var request = HttpRequest.newBuilder(url).header("Authorization", "Bearer " + settings.token())
                        .POST(HttpRequest.BodyPublishers.ofString("{\"maxBytes\":" + budget + "}")).build();
                var response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
                assertEquals(200, response.statusCode());
                assertTrue(response.body().length <= budget);
                var data = JsonParser.parseString(new String(response.body(), StandardCharsets.UTF_8))
                        .getAsJsonObject().getAsJsonObject("data");
                assertTrue(data.get("truncated").getAsBoolean());
                assertEquals("maxBytes", data.getAsJsonArray("truncationReasons").get(0).getAsString());
                assertTrue(data.getAsJsonObject("state").getAsJsonObject("nbt").size() > 0);
            }
        } finally {
            bridge.stop();
        }
    }
}
