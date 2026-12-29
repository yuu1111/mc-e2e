package dev.mce2e.legacy.server;

import static dev.mce2e.legacy.server.ServerBridge.requiredInt;
import static dev.mce2e.legacy.server.ServerBridge.requiredString;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.http.BridgeException;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Comparator;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.BlastingRecipe;
import net.minecraft.world.item.crafting.CampfireCookingRecipe;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.SingleItemRecipe;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.item.crafting.SmithingRecipe;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import net.minecraft.world.item.crafting.SmokingRecipe;
import net.minecraft.world.item.crafting.StonecutterRecipe;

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
        ResourceLocation id = ResourceLocation.tryParse(requiredString(request, byId ? "recipe" : "item"));
        if (id == null) {
            throw invalid("Invalid recipe or item ID");
        }
        RecipeManager manager = level.getServer().getRecipeManager();
        JsonArray recipes = new JsonArray();
        if (byId) {
            Recipe<?> recipe = manager.byKey(id).orElse(null);
            if (recipe == null) {
                return Map.of("success", false, "reason", "recipe_not_found");
            }
            JsonObject entry = describe(recipe);
            Container input = null;
            if (request.has("input")) {
                Class<?> type = inputType(recipe);
                if (type == null) {
                    return Map.of("success", false, "reason", "unsupported_recipe");
                }
                input = grid(request.get("input"), type);
                if (recipe instanceof SmithingRecipe) {
                    requireSlots(input, 3);
                } else if (recipe instanceof AbstractCookingRecipe || recipe instanceof SingleItemRecipe) {
                    requireSlots(input, 1);
                }
                evaluate(level, entry, recipe, input);
            }
            definition(level, recipe, entry);
            if (standard(recipe)) {
                ItemStack output = recipe.getResultItem(level.registryAccess());
                if (!output.isEmpty()) {
                    result(entry, output);
                }
            }
            ingredients(entry, recipe, input);
            recipes.add(entry);
        } else {
            manager.getRecipes().stream().filter(RecipeRead::standard)
                    .sorted(Comparator.comparing(recipe -> recipe.getId().toString()))
                    .forEach(recipe -> {
                        ItemStack output = recipe.getResultItem(level.registryAccess());
                        if (output.isEmpty() || !id.equals(BuiltInRegistries.ITEM.getKey(output.getItem()))) {
                            return;
                        }
                        JsonObject entry = describe(recipe);
                        result(entry, output);
                        ingredients(entry, recipe, null);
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

    private static Class<?> inputType(Recipe<?> recipe) {
        if (recipe instanceof CraftingRecipe) {
            return CraftingContainer.class;
        }
        if (recipe instanceof SmithingRecipe || recipe instanceof AbstractCookingRecipe || recipe instanceof SingleItemRecipe) {
            return Container.class;
        }
        return RecipeInputType.resolve(recipe.getClass(), Recipe.class,
                Container.class, SimpleContainer.class, CraftingContainer.class, TransientCraftingContainer.class);
    }

    private static void requireSlots(Container input, int slots) {
        if (input.getContainerSize() != slots) {
            throw invalid("Expected " + slots + " recipe slots");
        }
    }

    @SuppressWarnings("unchecked")
    private static <C extends Container> void evaluate(ServerLevel level, JsonObject entry, Recipe<C> recipe, Container input) {
        C container = (C) input;
        boolean matched = recipe.matches(container, level);
        entry.addProperty("matched", matched);
        if (recipe instanceof SmithingRecipe smithing) {
            JsonObject accepts = new JsonObject();
            accepts.addProperty("template", smithing.isTemplateIngredient(input.getItem(0)));
            accepts.addProperty("base", smithing.isBaseIngredient(input.getItem(1)));
            accepts.addProperty("addition", smithing.isAdditionIngredient(input.getItem(2)));
            entry.add("accepts", accepts);
        }
        if (!matched) {
            return;
        }
        ItemStack result = recipe.assemble(container, level.registryAccess());
        if (result.isEmpty()) {
            return;
        }
        entry.add("assembled", assembled(result));
        JsonArray remaining = new JsonArray();
        NonNullList<ItemStack> items = recipe.getRemainingItems(container);
        for (int cell = 0; cell < items.size(); cell++) {
            if (!items.get(cell).isEmpty()) {
                JsonObject stack = assembled(items.get(cell));
                stack.addProperty("cell", cell);
                remaining.add(stack);
            }
        }
        entry.add("remaining", remaining);
    }

    private static boolean standard(Recipe<?> recipe) {
        Class<?> type = recipe.getClass();
        return type == ShapedRecipe.class || type == ShapelessRecipe.class || type == SmeltingRecipe.class
                || type == BlastingRecipe.class || type == SmokingRecipe.class || type == CampfireCookingRecipe.class
                || type == StonecutterRecipe.class || type == SmithingTransformRecipe.class;
    }

    private static void definition(ServerLevel level, Recipe<?> recipe, JsonObject entry) {
        ResourceLocation id = recipe.getId();
        ResourceLocation path = new ResourceLocation(id.getNamespace(), "recipes/" + id.getPath() + ".json");
        Resource resource = level.getServer().getResourceManager().getResource(path).orElse(null);
        if (resource == null) {
            return;
        }
        try (BufferedReader reader = resource.openAsReader()) {
            JsonObject data = JsonParser.parseReader(reader).getAsJsonObject();
            if (data.has("type") && recipe.getSerializer() == BuiltInRegistries.RECIPE_SERIALIZER.get(
                    new ResourceLocation(data.get("type").getAsString()))) {
                entry.add("definition", data);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static JsonObject describe(Recipe<?> recipe) {
        JsonObject entry = new JsonObject();
        entry.addProperty("id", recipe.getId().toString());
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
        result.addProperty("item", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        result.addProperty("count", stack.getCount());
        entry.add("result", result);
    }

    private static JsonObject assembled(ItemStack stack) {
        JsonObject data = new JsonObject();
        data.addProperty("id", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        data.addProperty("count", stack.getCount());
        CompoundTag tag = stack.getTag();
        if (tag != null && tag.contains("Damage")) {
            JsonObject components = new JsonObject();
            components.addProperty("minecraft:damage", stack.getDamageValue());
            data.add("components", components);
        }
        if (tag != null && tag.size() > (tag.contains("Damage") ? 1 : 0)) {
            data.addProperty("tag", tag.toString());
        }
        return data;
    }

    private static void ingredients(JsonObject entry, Recipe<?> recipe, Container input) {
        NonNullList<Ingredient> cells = recipe.getIngredients();
        JsonArray ingredients = new JsonArray();
        for (int cell = 0; cell < cells.size(); cell++) {
            Ingredient ingredient = cells.get(cell);
            if (ingredient.isEmpty()) {
                continue;
            }
            JsonObject data = ingredient(cell, java.util.Arrays.stream(ingredient.getItems())
                    .map(candidate -> BuiltInRegistries.ITEM.getKey(candidate.getItem()).toString()));
            if (input != null) {
                data.addProperty("accepts", cell < input.getContainerSize() && ingredient.test(input.getItem(cell)));
            }
            ingredients.add(data);
        }
        entry.add("ingredients", ingredients);
    }

    private static JsonObject ingredient(int cell, Stream<String> candidates) {
        JsonArray alternatives = new JsonArray();
        candidates.distinct().sorted().forEachOrdered(alternatives::add);
        JsonObject ingredient = new JsonObject();
        ingredient.addProperty("cell", cell);
        ingredient.add("alternatives", alternatives);
        return ingredient;
    }

    private static Container grid(JsonElement value, Class<?> type) {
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
        NonNullList<ItemStack> stacks = NonNullList.create();
        for (JsonElement element : input.getAsJsonArray("stacks")) {
            stacks.add(element.isJsonNull() ? ItemStack.EMPTY : stack(element));
        }
        if (type == SimpleContainer.class || type == Container.class) {
            return new SimpleContainer(stacks.toArray(ItemStack[]::new));
        }
        return new TransientCraftingContainer(null, width, height, stacks);
    }

    private static ItemStack stack(JsonElement value) {
        if (!value.isJsonObject()) {
            throw invalid("Expected item stack or null");
        }
        JsonObject data = value.getAsJsonObject();
        ResourceLocation id = ResourceLocation.tryParse(requiredString(data, "id"));
        int count = data.has("count") ? requiredInt(data, "count") : 1;
        if (id == null || count < 1 || count > 99 || !BuiltInRegistries.ITEM.containsKey(id)) {
            throw invalid("Invalid item stack");
        }
        ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(id), count);
        if (stack.isEmpty()) {
            throw invalid("Expected non-empty item stack");
        }
        boolean taggedDamage = false;
        if (data.has("tag")) {
            try {
                CompoundTag tag = TagParser.parseTag(requiredString(data, "tag"));
                taggedDamage = tag.contains("Damage");
                stack.setTag(tag);
            } catch (CommandSyntaxException e) {
                throw invalid("Invalid item tag");
            }
        }
        if (data.has("components")) {
            if (!data.get("components").isJsonObject()) {
                throw invalid("Expected components object");
            }
            JsonObject components = data.getAsJsonObject("components");
            for (String key : components.keySet()) {
                if (!key.equals("minecraft:damage") || !stack.isDamageableItem()) {
                    throw invalid("Unsupported item component: " + key);
                }
                if (taggedDamage) {
                    throw invalid("Specify damage only once");
                }
                int damage = requiredInt(components, key);
                if (damage < 0) {
                    throw invalid("Expected non-negative damage");
                }
                stack.setDamageValue(damage);
            }
        }
        return stack;
    }

    private static BridgeException invalid(String message) {
        return BridgeException.badRequest(Protocol.INVALID_REQUEST, message);
    }
}
