package dev.mce2e.game.server.v1_18_2;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.server.packs.resources.ResourceManager;

class RecipeReadMethods {
    private static JsonObject readDefinition(ServerLevel level, ResourceLocation path) throws IOException {
        ResourceManager manager = level.getServer().getResourceManager();
        if (!manager.hasResource(path)) {
            return null;
        }
        try (Resource resource = manager.getResource(path)) {
            return new JsonParser().parse(new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
