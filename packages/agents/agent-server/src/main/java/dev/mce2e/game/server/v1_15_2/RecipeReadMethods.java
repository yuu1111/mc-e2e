package dev.mce2e.game.server.v1_15_2;

class RecipeReadMethods {
    private static int fixedSlots(Recipe<?> recipe) {
        return cookingSlots(recipe);
    }

    private static boolean standardSingleOrSmithing(Class<?> type) {
        return type == StonecutterRecipe.class;
    }

    private static void describeMatch(JsonObject entry, Recipe<?> recipe, Container input, boolean matched) {
        entry.addProperty("matched", matched);
    }

    private static JsonObject readDefinition(ServerLevel level, ResourceLocation path) throws IOException {
        ResourceManager manager = level.getServer().getResources();
        if (!manager.hasResource(path)) {
            return null;
        }
        try (Resource resource = manager.getResource(path)) {
            return new JsonParser().parse(new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
