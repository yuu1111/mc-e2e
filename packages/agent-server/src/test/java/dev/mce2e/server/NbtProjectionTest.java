package dev.mce2e.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.google.gson.JsonParser;
import dev.mce2e.protocol.BridgeException;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;

class NbtProjectionTest {
    @Test
    void extraKeysCannotExposeArbitraryTextBinaryOrCredentials() {
        var root = new CompoundTag();
        root.putInt("heat", 30);
        root.putInt("session_token", 42);
        root.putString("caption", "private");
        root.putByteArray("bytes", new byte[]{1, 2});
        root.putDouble("x", Double.NaN);
        assertEquals(Map.of(), new NbtProjection(null).project(root));
        var extra = JsonParser.parseString("[\"heat\",\"caption\",\"bytes\"]");
        assertEquals(Map.of("heat", 30), new NbtProjection(extra).project(root));
        assertThrows(BridgeException.class, () -> new NbtProjection(JsonParser.parseString("['session_token']")));
    }

    @Test
    void deepDataAndWideListsShareABoundedProjection() {
        var root = new CompoundTag();
        var child = root;
        for (int i = 0; i < 20; i++) {
            child.putInt("count", i);
            var next = new CompoundTag();
            child.put("slot", next);
            child = next;
        }
        Map<?, ?> value = new NbtProjection(null).project(root);
        for (int i = 0; i < 8; i++) {
            assertEquals(i, value.get("count"));
            value = (Map<?, ?>) value.get("slot");
        }
        assertEquals(Map.of(), value);

        var items = new ListTag();
        for (int i = 0; i < 128; i++) {
            var entry = new CompoundTag();
            for (String key : List.of("x", "y", "z", "count", "Slot", "Age", "Air", "Fire", "Health")) {
                entry.putInt(key, i);
            }
            items.add(entry);
        }
        var inventory = new CompoundTag();
        inventory.put("Items", items);
        var projected = (List<?>) new NbtProjection(null).project(inventory).get("Items");
        assertEquals(1024, 1 + projected.size() + projected.stream().mapToInt(item -> ((Map<?, ?>) item).size()).sum());
    }

    @Test
    void cyclesAndOversizedListsDoNotHideIndependentValues() {
        var root = new CompoundTag();
        root.put("slot", root);
        root.putInt("count", 1);
        var items = new ListTag();
        for (int i = 0; i < 140; i++) {
            var item = new CompoundTag();
            item.putInt("Slot", i);
            items.add(item);
        }
        root.put("Items", items);
        var result = new NbtProjection(null).project(root);
        assertEquals(2, result.size());
        assertEquals(1, result.get("count"));
        assertEquals(128, ((List<?>) result.get("Items")).size());
    }
}
