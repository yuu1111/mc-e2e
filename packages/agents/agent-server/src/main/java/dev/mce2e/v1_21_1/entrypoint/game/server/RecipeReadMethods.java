package dev.mce2e.v1_21_1.entrypoint.game.server;

import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeHolder;

class RecipeReadMethods {
    private static Recipe<?> lookup(RecipeManager manager, ResourceLocation id) {
        return manager.byKey(id).map(RecipeHolder::value).orElse(null);
    }

    private static Stream<Entry> entries(RecipeManager manager) {
        return manager.getRecipes().stream().map(holder -> new Entry(holder.id(), holder.value()));
    }

    private static boolean inspectInput(ServerLevel level, Recipe<?> recipe, JsonObject request, JsonObject entry) {
        RegistryOps<JsonElement> ops = level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        List<ItemStack> stacks = List.of();
        if (request.has("input")) {
            if (!(recipe instanceof CraftingRecipe crafting)) {
                return false;
            }
            Grid grid = grid(request.get("input"));
            stacks = decode(grid.stacks(), ops);
            CraftingInput input = CraftingInput.of(grid.width(), grid.height(), stacks);
            boolean matched = crafting.matches(input, level);
            entry.addProperty("matched", matched);
            if (matched) {
                ItemStack result = crafting.assemble(input, level.registryAccess());
                if (!result.isEmpty()) {
                    JsonObject assembled = ItemStack.CODEC.encodeStart(ops, result).getOrThrow().getAsJsonObject();
                    assembled.addProperty("count", result.getCount());
                    entry.add("assembled", assembled);
                }
            }
        }
        entry.add("definition", Recipe.CODEC.encodeStart(ops, recipe).getOrThrow());
        if (standard(recipe) || recipe instanceof CraftingRecipe) {
            ingredients(entry, recipe, stacks);
        }
        return true;
    }

    private static boolean standard(Recipe<?> recipe) {
        return recipe instanceof ShapedRecipe || recipe instanceof ShapelessRecipe
                || recipe instanceof AbstractCookingRecipe || recipe instanceof SingleItemRecipe || recipe instanceof SmithingTransformRecipe;
    }

    private static List<ItemStack> decode(JsonArray stacks, DynamicOps<JsonElement> ops) {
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
