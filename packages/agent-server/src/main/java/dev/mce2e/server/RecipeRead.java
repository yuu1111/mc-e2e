package dev.mce2e.server;

import static dev.mce2e.server.ServerBridge.requiredString;

import com.google.gson.JsonObject;
import dev.mce2e.protocol.BridgeException;
import dev.mce2e.protocol.Protocol;
import java.util.Comparator;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.SingleItemRecipe;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import net.minecraft.world.item.crafting.display.SlotDisplay;

final class RecipeRead {
    private RecipeRead() {}

    static Map<String, ?> query(RecipeManager manager, JsonObject request, NbtProjection projection) {
        boolean byId = request.has("recipe");
        if (byId == request.has("item")) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Specify exactly one of recipe or item");
        }
        var id = Identifier.tryParse(requiredString(request, byId ? "recipe" : "item"));
        if (id == null) throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Invalid recipe or item ID");
        var recipes = new ListTag();
        if (byId) {
            var holder = manager.byKey(ResourceKey.create(Registries.RECIPE, id)).orElse(null);
            if (holder != null && !append(recipes, holder, null)) {
                return Map.of("success", false, "reason", "unsupported_recipe");
            }
        } else {
            manager.getRecipes().stream().sorted(Comparator.comparing(holder -> holder.id().identifier().toString()))
                    .forEach(holder -> append(recipes, holder, id));
        }
        if (recipes.isEmpty()) return Map.of("success", false, "reason", "recipe_not_found");
        var state = new CompoundTag();
        state.putInt("matches", recipes.size());
        state.put("recipes", recipes);
        return projection.success(projection.project(state));
    }

    private static boolean append(ListTag recipes, RecipeHolder<?> holder, Identifier requestedItem) {
        var recipe = holder.value();
        if (!(recipe instanceof ShapedRecipe || recipe instanceof ShapelessRecipe
                || recipe instanceof SingleItemRecipe || recipe instanceof SmithingTransformRecipe)) return false;
        var displays = recipe.display();
        if (displays.size() != 1 || !(displays.getFirst().result() instanceof SlotDisplay.ItemStackSlotDisplay output)) {
            return false;
        }
        ItemStackTemplate stack = output.stack();
        var item = BuiltInRegistries.ITEM.getKey(stack.item().value());
        if (requestedItem != null && !requestedItem.equals(item)) return false;
        var placement = recipe.placementInfo();
        if (placement.isImpossibleToPlace()) return false;
        var entry = new CompoundTag();
        entry.putString("id", holder.id().identifier().toString());
        entry.putString("type", BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType()).toString());
        entry.putString("serializer", BuiltInRegistries.RECIPE_SERIALIZER.getKey(recipe.getSerializer()).toString());
        if (recipe instanceof ShapedRecipe shaped) {
            entry.putInt("width", shaped.getWidth());
            entry.putInt("height", shaped.getHeight());
        }
        var result = new CompoundTag();
        result.putString("item", item.toString());
        result.putInt("count", stack.count());
        entry.put("result", result);
        var ingredients = new ListTag();
        var cells = placement.slotsToIngredientIndex();
        for (int cell = 0; cell < cells.size(); cell++) {
            int index = cells.getInt(cell);
            if (index == PlacementInfo.EMPTY_SLOT) continue;
            var ingredient = placement.ingredients().get(index);
            ingredients.add(ingredient(cell, ingredient.items()
                    .map(candidate -> BuiltInRegistries.ITEM.getKey(candidate.value()).toString())));
        }
        entry.put("ingredients", ingredients);
        recipes.add(entry);
        return true;
    }

    static CompoundTag ingredient(int cell, Stream<String> candidates) {
        var alternatives = new ListTag();
        candidates.distinct().sorted().map(StringTag::valueOf).forEach(alternatives::add);
        var ingredient = new CompoundTag();
        ingredient.putInt("cell", cell);
        ingredient.put("alternatives", alternatives);
        return ingredient;
    }
}
