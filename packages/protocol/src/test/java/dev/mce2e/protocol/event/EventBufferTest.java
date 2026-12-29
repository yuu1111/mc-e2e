package dev.mce2e.protocol.event;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import dev.mce2e.protocol.http.BridgeException;
import java.util.Map;
import org.junit.jupiter.api.Test;

class EventBufferTest {
    @Test
    void filteredPagesResumeWithoutRepeatingOrSkippingMatches() {
        var ring = new EventBuffer();
        for (int i = 1; i <= 4099; i++) ring.record(i % 2 == 0 ? "example:charge" : "other", Map.of("n", i));
        JsonObject query = new JsonObject();
        query.addProperty("type", "example:charge");
        query.addProperty("limit", 2);
        var page = ring.read(query);
        assertEquals(3, page.get("dropped").getAsInt());
        assertEquals(4, page.get("oldest").getAsInt());
        assertEquals(4099, page.get("latest").getAsInt());
        assertEquals(6, page.get("next").getAsInt());
        query.add("after", page.get("next"));
        var next = ring.read(query);
        assertEquals(0, next.get("dropped").getAsInt());
        assertEquals(8, next.getAsJsonArray("events").get(0).getAsJsonObject().get("seq").getAsInt());
        query.addProperty("after", 4098);
        assertEquals(4099, ring.read(query).get("next").getAsInt());
        query.addProperty("after", 4100);
        assertThrows(BridgeException.class, () -> ring.read(query));
    }

    @Test
    void tailKeepsOnlyLatestAndSnapshotsMutablePayload() {
        var ring = new EventBuffer();
        JsonObject mutable = new JsonObject();
        mutable.addProperty("active", true);
        ring.record("large", Map.of("s", "x".repeat(65537)));
        ring.record("example:charge", Map.of("machine", mutable));
        mutable.addProperty("active", false);
        JsonObject query = new JsonObject();
        assertTrue(ring.read(query).getAsJsonArray("events").get(0).getAsJsonObject()
                .getAsJsonObject("data").get("truncated").getAsBoolean());
        query.addProperty("tail", true);
        query.addProperty("limit", 1);
        var entries = ring.read(query).getAsJsonArray("events");
        assertEquals(1, entries.size());
        assertTrue(entries.get(0).getAsJsonObject().getAsJsonObject("data").getAsJsonObject("machine").get("active").getAsBoolean());
    }

    @Test
    void largeEventsRetainDataUntilTheAggregateBudgetEvictsOlderEntries() {
        var ring = new EventBuffer();
        String type = "example:" + "t".repeat(256);
        String value = "v".repeat(65000);
        for (int i = 0; i < 520; i++) ring.record(type, Map.of("value", value));
        var query = new JsonObject();
        query.addProperty("limit", 1);
        var result = ring.read(query);
        assertTrue(result.get("dropped").getAsInt() > 0);
        var event = result.getAsJsonArray("events").get(0).getAsJsonObject();
        assertEquals(value, event.getAsJsonObject("data").get("value").getAsString());
    }
}
