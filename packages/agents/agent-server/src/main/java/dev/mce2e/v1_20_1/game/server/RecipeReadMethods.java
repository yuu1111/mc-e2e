package dev.mce2e.v1_20_1.game.server;

import com.google.gson.JsonParser;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.crafting.BlastingRecipe;
import net.minecraft.world.item.crafting.CampfireCookingRecipe;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.item.crafting.SmithingRecipe;
import net.minecraft.world.item.crafting.SmokingRecipe;
import net.minecraft.world.item.crafting.StonecutterRecipe;

class RecipeReadMethods {
    private static Recipe<?> lookup(RecipeManager manager, ResourceLocation id) {
        return manager.byKey(id).orElse(null);
    }

    private static Stream<Entry> entries(RecipeManager manager) {
        return manager.getRecipes().stream().map(recipe -> new Entry(recipe.getId(), recipe));
    }

    private static boolean inspectInput(ServerLevel level, Recipe<?> recipe, JsonObject request, JsonObject entry) {
        Container input = null;
        if (request.has("input")) {
            Class<? extends Container> type = inputType(recipe);
            input = type == null ? null : container(grid(request.get("input")), type);
            if (input == null) {
                return false;
            }
            int slots = fixedSlots(recipe);
            if (slots != 0) {
                requireSlots(input, slots);
            }
            evaluate(level, entry, recipe, input);
        }
        definition(level, recipe, entry);
        List<ItemStack> items = List.of();
        if (input != null) {
            items = java.util.stream.IntStream.range(0, input.getContainerSize()).mapToObj(input::getItem).toList();
        }
        ingredients(entry, recipe, items);
        return true;
    }

    private static Class<? extends Container> inputType(Recipe<?> recipe) {
        if (recipe instanceof CraftingRecipe) {
            return CraftingContainer.class;
        }
        if (fixedSlots(recipe) != 0) {
            return Container.class;
        }
        return RecipeInputType.resolve(recipe.getClass(), Recipe.class, Container.class);
    }

    private static void requireSlots(Container input, int slots) {
        if (input.getContainerSize() != slots) {
            throw invalid("Expected " + slots + " recipe slots");
        }
    }

    @SuppressWarnings("unchecked")
    private static <C extends Container> void evaluate(ServerLevel level, JsonObject entry, Recipe<C> recipe, Container input) {
        C container = (C) input;
        boolean matched = matchesInput(recipe, container, level);
        describeMatch(entry, recipe, input, matched);
        if (!matched) {
            return;
        }
        ItemStack result = assemble(recipe, container, level);
        if (result.isEmpty()) {
            return;
        }
        entry.add("assembled", assembled(result));
        JsonArray remaining = new JsonArray();
        NonNullList<ItemStack> items = remainingItems(recipe, container);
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
                || standardSingleOrSmithing(type);
    }

    private static int fixedSlots(Recipe<?> recipe) {
        return recipe instanceof SmithingRecipe ? 3 : cookingSlots(recipe);
    }

    private static int cookingSlots(Recipe<?> recipe) {
        return recipe instanceof AbstractCookingRecipe || recipe instanceof SingleItemRecipe ? 1 : 0;
    }

    private static boolean standardSingleOrSmithing(Class<?> type) {
        return type == StonecutterRecipe.class || type == SmithingTransformRecipe.class;
    }

    private static void describeMatch(JsonObject entry, Recipe<?> recipe, Container input, boolean matched) {
        entry.addProperty("matched", matched);
        if (recipe instanceof SmithingRecipe smithing) {
            JsonObject accepts = new JsonObject();
            accepts.addProperty("template", smithing.isTemplateIngredient(input.getItem(0)));
            accepts.addProperty("base", smithing.isBaseIngredient(input.getItem(1)));
            accepts.addProperty("addition", smithing.isAdditionIngredient(input.getItem(2)));
            entry.add("accepts", accepts);
        }
    }

    private static <C extends Container> ItemStack assemble(Recipe<C> recipe, C input, ServerLevel level) {
        return recipe.assemble(input, level.registryAccess());
    }

    private static CraftingContainer crafting(Class<?> type, int width, int height, NonNullList<ItemStack> stacks) {
        return type == CraftingContainer.class || type == TransientCraftingContainer.class
                ? new TransientCraftingContainer(null, width, height, stacks) : null;
    }

    private static void definition(ServerLevel level, Recipe<?> recipe, JsonObject entry) {
        ResourceLocation id = recipe.getId();
        ResourceLocation path = new ResourceLocation(id.getNamespace(), "recipes/" + id.getPath() + ".json");
        try {
            JsonObject data = readDefinition(level, path);
            if (data != null && data.has("type") && recipe.getSerializer() == BuiltInRegistries.RECIPE_SERIALIZER.get(
                    new ResourceLocation(data.get("type").getAsString()))) {
                entry.add("definition", data);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static JsonObject readDefinition(ServerLevel level, ResourceLocation path) throws IOException {
        Resource resource = level.getServer().getResourceManager().getResource(path).orElse(null);
        if (resource == null) {
            return null;
        }
        try (BufferedReader reader = resource.openAsReader()) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private static JsonObject assembled(ItemStack stack) {
        JsonObject data = new JsonObject();
        data.addProperty("id", ServerBridge.itemKey(stack.getItem()).toString());
        data.addProperty("count", stack.getCount());
        CompoundTag tag = stack.getTag();
        if (hasDamage(stack, tag)) {
            JsonObject components = new JsonObject();
            components.addProperty("minecraft:damage", stack.getDamageValue());
            data.add("components", components);
        }
        if (tag != null && tag.size() > (tag.contains("Damage") ? 1 : 0)) {
            data.addProperty("tag", tag.toString());
        }
        return data;
    }

    private static Container container(Grid layout, Class<? extends Container> type) {
        int width = layout.width();
        int height = layout.height();
        NonNullList<ItemStack> stacks = NonNullList.create();
        for (JsonElement element : layout.stacks()) {
            stacks.add(element.isJsonNull() ? ItemStack.EMPTY : stack(element));
        }
        if (type == SimpleContainer.class || type == Container.class) {
            return new SimpleContainer(stacks.toArray(ItemStack[]::new));
        }
        CraftingContainer crafting = crafting(type, width, height, stacks);
        if (crafting != null) {
            return crafting;
        }
        ItemStack[] copies = stacks.stream().map(ItemStack::copy).toArray(ItemStack[]::new);
        return RecipeInputType.construct(type, copies, container -> {
            if (container.getContainerSize() != stacks.size()) {
                return false;
            }
            if (container instanceof CraftingContainer grid && (grid.getWidth() != width || grid.getHeight() != height)) {
                return false;
            }
            for (int cell = 0; cell < stacks.size(); cell++) {
                if (!ItemStack.matches(stacks.get(cell), container.getItem(cell))) {
                    return false;
                }
            }
            return true;
        });
    }

    private static ItemStack stack(JsonElement value) {
        if (!value.isJsonObject()) {
            throw invalid("Expected item stack or null");
        }
        JsonObject data = value.getAsJsonObject();
        ResourceLocation id = ServerBridge.parseKey(requiredString(data, "id"));
        int count = data.has("count") ? requiredInt(data, "count") : 1;
        if (id == null || count < 1 || count > 99 || !ServerBridge.hasItem(id)) {
            throw invalid("Invalid item stack");
        }
        ItemStack stack = new ItemStack(ServerBridge.item(id), count);
        if (stack.isEmpty()) {
            throw invalid("Expected non-empty item stack");
        }
        boolean taggedDamage = false;
        if (data.has("tag")) {
            CompoundTag tag = parseTag(requiredString(data, "tag"));
            taggedDamage = tag.contains("Damage");
            stack.setTag(tag);
        }
        if (data.has("components")) {
            if (!data.get("components").isJsonObject()) {
                throw invalid("Expected components object");
            }
            JsonObject components = data.getAsJsonObject("components");
            for (java.util.Map.Entry<String, com.google.gson.JsonElement> component : components.entrySet()) {
                String key = component.getKey();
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
                setDamage(stack, damage);
            }
        }
        return stack;
    }

    private static <C extends Container> boolean matchesInput(Recipe<C> recipe, C input, ServerLevel level) {
        return recipe.matches(input, level);
    }

    private static <C extends Container> NonNullList<ItemStack> remainingItems(Recipe<C> recipe, C input) {
        return recipe.getRemainingItems(input);
    }

    private static CompoundTag parseTag(String text) {
        try {
            return TagParser.parseTag(text);
        } catch (CommandSyntaxException e) {
            throw invalid("Invalid item tag");
        }
    }

    private static boolean hasDamage(ItemStack stack, CompoundTag tag) {
        return tag != null && tag.contains("Damage");
    }

    private static void setDamage(ItemStack stack, int value) {
        stack.setDamageValue(value);
    }
}
