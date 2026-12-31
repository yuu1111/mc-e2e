package dev.mce2e.v26_4_1.server.read;

import static dev.mce2e.server.request.RequestFields.requiredInt;
import static dev.mce2e.server.request.RequestFields.requiredString;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.http.BridgeException;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.SingleItemRecipe;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;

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
        Identifier id = Identifier.tryParse(requiredString(request, byId ? "recipe" : "item"));
        if (id == null) {
            throw invalid("Invalid recipe or item ID");
        }
        RecipeManager manager = level.getServer().getRecipeManager();
        JsonArray recipes = new JsonArray();
        if (byId) {
            RecipeHolder<?> holder = manager.byKey(ResourceKey.create(Registries.RECIPE, id)).orElse(null);
            if (holder == null) {
                return Map.of("success", false, "reason", "recipe_not_found");
            }
            Recipe<?> recipe = holder.value();
            RegistryOps<JsonElement> ops = level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
            JsonObject entry = describe(holder);
            List<ItemStack> stacks = List.of();
            if (request.has("input")) {
                if (!(recipe instanceof CraftingRecipe crafting)) {
                    return Map.of("success", false, "reason", "unsupported_recipe");
                }
                Grid grid = grid(request.get("input"));
                stacks = grid.decode(ops);
                CraftingInput input = CraftingInput.of(grid.width(), grid.height(), stacks);
                boolean matched = crafting.matches(input, level);
                entry.addProperty("matched", matched);
                if (matched) {
                    ItemStack result = crafting.assemble(input);
                    if (!result.isEmpty()) {
                        JsonObject assembled = ItemStack.CODEC.encodeStart(ops, result).getOrThrow().getAsJsonObject();
                        assembled.addProperty("count", result.getCount());
                        entry.add("assembled", assembled);
                    }
                }
            }
            entry.add("definition", Recipe.DIRECT_CODEC.encodeStart(ops, recipe).getOrThrow());
            if (standard(recipe)) {
                ItemStackTemplate output = output(recipe);
                if (output != null) {
                    result(entry, output);
                }
            }
            if (standard(recipe) || recipe instanceof CraftingRecipe) {
                ingredients(entry, recipe, stacks);
            }
            recipes.add(entry);
        } else {
            manager.getRecipes().stream().sorted(Comparator.comparing(holder -> holder.id().identifier().toString()))
                    .forEach(holder -> {
                        Recipe<?> recipe = holder.value();
                        if (!standard(recipe)) {
                            return;
                        }
                        ItemStackTemplate output = output(recipe);
                        if (output == null || !id.equals(BuiltInRegistries.ITEM.getKey(output.item().value()))) {
                            return;
                        }
                        if (recipe.placementInfo().isImpossibleToPlace()) {
                            return;
                        }
                        JsonObject entry = describe(holder);
                        result(entry, output);
                        ingredients(entry, recipe, List.of());
                        recipes.add(entry);
                    });
        }
        if (recipes.isEmpty()) {
            return Map.of("success", false, "reason", "recipe_not_found");
        }
        JsonObject state = new JsonObject();
        state.addProperty("matches", recipes.size());
        state.add("recipes", recipes);
        return projection.success(projection.projectJson(state));
    }

    private static boolean standard(Recipe<?> recipe) {
        return recipe instanceof ShapedRecipe || recipe instanceof ShapelessRecipe
                || recipe instanceof SingleItemRecipe || recipe instanceof SmithingTransformRecipe;
    }

    private static ItemStackTemplate output(Recipe<?> recipe) {
        List<RecipeDisplay> displays = recipe.display();
        return displays.size() == 1 && displays.getFirst().result() instanceof SlotDisplay.ItemStackSlotDisplay output
                ? output.stack() : null;
    }

    private static JsonObject describe(RecipeHolder<?> holder) {
        Recipe<?> recipe = holder.value();
        JsonObject entry = new JsonObject();
        entry.addProperty("id", holder.id().identifier().toString());
        entry.addProperty("type", BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType()).toString());
        entry.addProperty("serializer", BuiltInRegistries.RECIPE_SERIALIZER.getKey(recipe.getSerializer()).toString());
        if (recipe instanceof ShapedRecipe shaped) {
            entry.addProperty("width", shaped.getWidth());
            entry.addProperty("height", shaped.getHeight());
        }
        return entry;
    }

    private static void result(JsonObject entry, ItemStackTemplate stack) {
        JsonObject result = new JsonObject();
        result.addProperty("item", BuiltInRegistries.ITEM.getKey(stack.item().value()).toString());
        result.addProperty("count", stack.count());
        entry.add("result", result);
    }

    private static void ingredients(JsonObject entry, Recipe<?> recipe, List<ItemStack> stacks) {
        PlacementInfo placement = recipe.placementInfo();
        if (placement.isImpossibleToPlace()) {
            return;
        }
        JsonArray ingredients = new JsonArray();
        IntList cells = placement.slotsToIngredientIndex();
        for (int cell = 0; cell < cells.size(); cell++) {
            int index = cells.getInt(cell);
            if (index == PlacementInfo.EMPTY_SLOT) {
                continue;
            }
            Ingredient ingredient = placement.ingredients().get(index);
            JsonObject data = ingredient(cell, ingredient.items()
                    .map(candidate -> BuiltInRegistries.ITEM.getKey(candidate.value()).toString()));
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

    record Grid(int width, int height, JsonArray stacks) {
        List<ItemStack> decode(DynamicOps<JsonElement> ops) {
            ArrayList<ItemStack> items = new ArrayList<ItemStack>(stacks.size());
            for (JsonElement value : stacks) {
                if (value.isJsonNull()) {
                    items.add(ItemStack.EMPTY);
                    continue;
                }
                if (!value.isJsonObject()) {
                    throw invalid("Expected item stack or null");
                }
                JsonObject data = value.getAsJsonObject();
                requiredString(data, "id");
                if (data.has("count") && requiredInt(data, "count") < 1) {
                    throw invalid("Expected positive count");
                }
                if (data.has("components") && !data.get("components").isJsonObject()) {
                    throw invalid("Expected components object");
                }
                ItemStack stack = ItemStack.CODEC.parse(ops, value).result().orElseThrow(() -> invalid("Invalid item stack or components"));
                items.add(stack);
            }
            return items;
        }
    }

    private static BridgeException invalid(String message) {
        return BridgeException.badRequest(Protocol.INVALID_REQUEST, message);
    }
}
