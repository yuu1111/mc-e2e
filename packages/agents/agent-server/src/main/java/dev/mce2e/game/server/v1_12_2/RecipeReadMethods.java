package dev.mce2e.game.server.v1_12_2;

import net.minecraft.nbt.NBTException;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.registries.IForgeRegistry;

class RecipeReadMethods {
    private static Recipe lookupAt(ServerLevel level, ResourceLocation id) {
        return lookup(ForgeRegistries.RECIPES, id);
    }

    private static Recipe lookup(IForgeRegistry<Recipe> registry, ResourceLocation id) {
        return registry.getValue(id);
    }

    private static Stream<Entry> entriesAt(ServerLevel level) {
        return entries(ForgeRegistries.RECIPES);
    }

    private static Stream<Entry> entries(IForgeRegistry<Recipe> registry) {
        return registry.getEntries().stream().map(row -> new Entry(row.getKey(), row.getValue()));
    }

    private static boolean emptyIngredient(Ingredient ingredient) {
        return ingredient == Ingredient.EMPTY;
    }

    private static JsonObject describe(ResourceLocation id, Recipe recipe) {
        JsonObject entry = new JsonObject();
        entry.addProperty("id", id.toString());
        entry.addProperty("type", "minecraft:crafting");
        if (recipe instanceof ShapedRecipe shaped) {
            entry.addProperty("serializer", "minecraft:crafting_shaped");
            entry.addProperty("width", shaped.getWidth());
            entry.addProperty("height", shaped.getHeight());
        } else if (recipe instanceof ShapelessRecipe) {
            entry.addProperty("serializer", "minecraft:crafting_shapeless");
        }
        return entry;
    }

    private static Class<? extends Container> inputType(Recipe recipe) {
        return CraftingContainer.class;
    }

    private static boolean matchesInput(Recipe recipe, Container input, ServerLevel level) {
        return recipe.matches((CraftingContainer) input, level);
    }

    private static ItemStack assemble(Recipe recipe, Container input, ServerLevel level) {
        return recipe.getCraftingResult((CraftingContainer) input);
    }

    private static NonNullList<ItemStack> remainingItems(Recipe recipe, Container input) {
        return recipe.getRemainingItems((CraftingContainer) input);
    }

    private static int cookingSlots(Recipe recipe) {
        return 0;
    }

    private static boolean standardSingleOrSmithing(Class<?> type) {
        return false;
    }

    private static void definition(ServerLevel level, Recipe recipe, JsonObject entry) {
        try {
            JsonObject data = readDefinition(level, recipe.getRegistryName());
            if (data != null && data.has("type")) {
                entry.addProperty("serializer", new ResourceLocation(data.get("type").getAsString()).toString());
                entry.add("definition", data);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static JsonObject readDefinition(ServerLevel level, ResourceLocation id) throws IOException {
        String file = "/assets/" + id.getNamespace() + "/recipes/" + id.getPath() + ".json";
        try (java.io.InputStream input = Recipe.class.getResourceAsStream(file)) {
            if (input == null) {
                return null;
            }
            return new JsonParser().parse(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static CompoundTag parseTag(String text) {
        try {
            return TagParser.parseTag(text);
        } catch (NBTException e) {
            throw invalid("Invalid item tag");
        }
    }

    private static boolean hasDamage(ItemStack stack, CompoundTag tag) {
        return stack.isItemStackDamageable() && stack.getItemDamage() != 0;
    }

    private static void setDamage(ItemStack stack, int value) {
        stack.setItemDamage(value);
    }
}
