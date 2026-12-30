package dev.mce2e.server.read;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mce2e.protocol.Api;
import dev.mce2e.protocol.http.BridgeException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

class ServerReadTest {
    @Test
    void implicitPlayerRequiresExactlyOneCandidate() {
        assertNull(ServerRead.solePlayer(List.of()));
        assertEquals("one", ServerRead.solePlayer(List.of("one")));
        assertNull(ServerRead.solePlayer(List.of("one", "two")));
    }

    @Test
    void recipeAlternativesPreserveGridPositionAndUseStableUniqueIds() {
        var cell = RecipeRead.ingredient(7, Stream.of("minecraft:oak_planks", "minecraft:birch_planks", "minecraft:oak_planks"));
        var projection = new NbtProjection(new JsonObject());
        assertEquals(Map.of("cell", 7, "alternatives", List.of("minecraft:birch_planks", "minecraft:oak_planks")),
                projection.projectJson(cell));
    }

    @Test
    void invalidCraftingDimensionsCannotChangeCellAlignment() {
        var input = JsonParser.parseString("{width:1,height:2,stacks:[null]}").getAsJsonObject();
        assertThrows(BridgeException.class, () -> RecipeRead.grid(input));
        input.getAsJsonArray("stacks").add(new JsonObject());
        assertTrue(RecipeRead.grid(input).stacks().get(0).isJsonNull());
        input.addProperty("height", 1.75);
        assertThrows(BridgeException.class, () -> RecipeRead.grid(input));
    }

    @Test
    void recipeJsonKeepsTypedFlagsAndLimitsNestedComponents() {
        var limits = new JsonObject();
        limits.addProperty("maxDepth", 3);
        var projection = new NbtProjection(limits);
        var data = JsonParser.parseString("{matched:false,items:[{flag:true,components:{nested:123}}]}").getAsJsonObject();
        var state = projection.projectJson(data);
        assertEquals(Map.of("matched", false, "items", List.of(Map.of("flag", true, "components", Map.of()))), state);
        assertEquals(List.of("maxDepth"), projection.success(state).get("truncationReasons"));
    }

    @Test
    void unregisteredBlockKeepsNbtAndReportsWhereItCameFrom() {
        var tag = new CompoundTag();
        tag.putString("id", "minecraft:chest");
        tag.putString("mod:表示名", "チェスト");
        var response = new NbtProjection(new JsonObject()).inspection(tag);
        assertEquals("nbt", response.get("source"));
        assertEquals(false, response.get("truncated"));
        assertEquals(Map.of("id", "minecraft:chest", "mod:表示名", "チェスト"), response.get("state"));
    }

    @Test
    void fallbackStillReportsTruncationWithinTheResponseBudget() {
        var tag = new CompoundTag();
        tag.putString("display", "テスト".repeat(100));
        var request = new JsonObject();
        request.addProperty("maxBytes", 256);
        var response = new NbtProjection(request).inspection(tag);
        var json = new GsonBuilder().disableHtmlEscaping().create().toJson(new Api.Success(true, response));
        assertTrue(json.getBytes(StandardCharsets.UTF_8).length <= 256);
        assertEquals("nbt", response.get("source"));
        assertEquals(true, response.get("truncated"));
        assertEquals(List.of("maxBytes"), response.get("truncationReasons"));
    }
}
