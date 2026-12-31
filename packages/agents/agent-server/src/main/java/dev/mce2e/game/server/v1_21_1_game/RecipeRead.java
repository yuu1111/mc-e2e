package dev.mce2e.game.server.v1_21_1_game;

import static dev.mce2e.game.server.ServerBridge.requiredInt;
import static dev.mce2e.game.server.ServerBridge.requiredString;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.http.BridgeException;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.SingleItemRecipe;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;

final class RecipeRead {
    private RecipeRead() {}

    static Map<String, ?> query(ServerLevel level, JsonObject request, NbtProjection projection) {
        boolean byId = request.has("recipe");
        if (byId == request.has("item")) {
            throw invalid("Specify exactly one of recipe or item");
        }
        if (!byId && request.has("input")) {
            throw invalid("input requires recipe");
        }
        ResourceLocation id = ServerBridge.parseKey(requiredString(request, byId ? "recipe" : "item"));
        if (id == null) {
            throw invalid("Invalid recipe or item ID");
        }
        JsonArray recipes = new JsonArray();
        if (byId) {
            Recipe<?> recipe = lookupAt(level, id);
            if (recipe == null) {
                return Map.of("success", false, "reason", "recipe_not_found");
            }
            JsonObject entry = describe(id, recipe);
            if (!inspectInput(level, recipe, request, entry)) {
                return Map.of("success", false, "reason", "unsupported_recipe");
            }
            if (standard(recipe)) {
                ItemStack output = resultItem(recipe, level);
                if (!output.isEmpty()) {
                    result(entry, output);
                }
            }
            recipes.add(entry);
        } else {
            entriesAt(level).filter(entry -> standard(entry.recipe()))
                    .sorted(Comparator.comparing(entry -> entry.id().toString()))
                    .forEach(candidate -> {
                        Recipe<?> recipe = candidate.recipe();
                        ItemStack output = resultItem(recipe, level);
                        if (output.isEmpty() || !id.equals(ServerBridge.itemKey(output.getItem()))) {
                            return;
                        }
                        JsonObject entry = describe(candidate.id(), recipe);
                        result(entry, output);
                        ingredients(entry, recipe, List.of());
                        recipes.add(entry);
                    });
        }
        if (recipes.size() == 0) {
            return Map.of("success", false, "reason", "recipe_not_found");
        }
        JsonObject state = new JsonObject();
        state.addProperty("matches", recipes.size());
        state.add("recipes", recipes);
        return projection.success(projection.projectJson(state));
    }

    private static ItemStack resultItem(Recipe<?> recipe, ServerLevel level) {
        return recipe.getResultItem(level.registryAccess());
    }

    private record Entry(ResourceLocation id, Recipe<?> recipe) {}

    private static JsonObject describe(ResourceLocation id, Recipe<?> recipe) {
        JsonObject entry = new JsonObject();
        entry.addProperty("id", id.toString());
        entry.addProperty("type", BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType()).toString());
        entry.addProperty("serializer", BuiltInRegistries.RECIPE_SERIALIZER.getKey(recipe.getSerializer()).toString());
        if (recipe instanceof ShapedRecipe shaped) {
            entry.addProperty("width", shaped.getWidth());
            entry.addProperty("height", shaped.getHeight());
        }
        return entry;
    }

    private static void result(JsonObject entry, ItemStack stack) {
        JsonObject result = new JsonObject();
        result.addProperty("item", ServerBridge.itemKey(stack.getItem()).toString());
        result.addProperty("count", stack.getCount());
        entry.add("result", result);
    }

    private static void ingredients(JsonObject entry, Recipe<?> recipe, List<ItemStack> stacks) {
        NonNullList<Ingredient> cells = recipe.getIngredients();
        JsonArray ingredients = new JsonArray();
        for (int cell = 0; cell < cells.size(); cell++) {
            Ingredient ingredient = cells.get(cell);
            if (emptyIngredient(ingredient)) {
                continue;
            }
            JsonObject data = ingredient(cell, java.util.Arrays.stream(ingredient.getItems())
                    .map(candidate -> ServerBridge.itemKey(candidate.getItem()).toString()));
            if (!stacks.isEmpty()) {
                data.addProperty("accepts", cell < stacks.size() && ingredient.test(stacks.get(cell)));
            }
            ingredients.add(data);
        }
        entry.add("ingredients", ingredients);
    }

    static JsonObject ingredient(int cell, Stream<String> candidates) {
        JsonArray alternatives = new JsonArray();
        candidates.distinct().sorted().forEachOrdered(alternatives::add);
        JsonObject ingredient = new JsonObject();
        ingredient.addProperty("cell", cell);
        ingredient.add("alternatives", alternatives);
        return ingredient;
    }

    static Grid grid(JsonElement value) {
        if (!value.isJsonObject()) {
            throw invalid("Expected input object");
        }
        JsonObject input = value.getAsJsonObject();
        int width = requiredInt(input, "width");
        int height = requiredInt(input, "height");
        if (width < 1 || width > 3 || height < 1 || height > 3) {
            throw invalid("Expected 1..3 for width and height");
        }
        if (!input.has("stacks") || !input.get("stacks").isJsonArray()
                || input.getAsJsonArray("stacks").size() != width * height) {
            throw invalid("Expected width * height stacks");
        }
        return new Grid(width, height, input.getAsJsonArray("stacks"));
    }

    record Grid(int width, int height, JsonArray stacks) {}

    private static BridgeException invalid(String message) {
        return BridgeException.badRequest(Protocol.INVALID_REQUEST, message);
    }

    private static Recipe<?> lookupAt(ServerLevel level, ResourceLocation id) {
        return lookup(level.getServer().getRecipeManager(), id);
    }

    private static Stream<Entry> entriesAt(ServerLevel level) {
        return entries(level.getServer().getRecipeManager());
    }

    private static boolean emptyIngredient(Ingredient ingredient) {
        return ingredient.isEmpty();
    }
}
