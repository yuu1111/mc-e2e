package dev.mce2e.v1_11_2.game.server;

import com.google.gson.JsonObject;
import java.util.Map;
import net.minecraft.world.WorldServer;

final class RecipeRead {
    private RecipeRead() {}

    static Map<String, ?> query(WorldServer level, JsonObject request, NbtProjection projection) {
        return Map.of("success", false, "reason", "recipe_unsupported");
    }
}
