package dev.mce2e.v1_16_5.game.server;

import dev.mce2e.game.server.mixin.ServerResourcesAccess;

class RecipeReadMethods {
    private static JsonObject readDefinition(ServerLevel level, ResourceLocation path) throws IOException {
        ResourceManager manager = ((ServerResourcesAccess) level.getServer()).mce2e$resources().getResourceManager();
        if (!manager.hasResource(path)) {
            return null;
        }
        try (Resource resource = manager.getResource(path)) {
            return new JsonParser().parse(new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
