package dev.mce2e.v1_13_2.game.server;

import java.io.FileNotFoundException;
import net.minecraftforge.common.crafting.VanillaRecipeTypes;
import net.minecraftforge.common.extensions.IForgeRecipe;

class RecipeReadMethods {
    private static Recipe lookup(RecipeManager manager, ResourceLocation id) {
        return manager.getRecipe(id);
    }

    private static JsonObject describe(ResourceLocation id, Recipe recipe) {
        JsonObject entry = new JsonObject();
        entry.addProperty("id", id.toString());
        IForgeRecipe forge = recipe;
        entry.addProperty("type", forge.getType().getId().toString());
        entry.addProperty("serializer", recipe.getSerializer().getName().toString());
        if (recipe instanceof ShapedRecipe shaped) {
            entry.addProperty("width", shaped.getWidth());
            entry.addProperty("height", shaped.getHeight());
        }
        return entry;
    }

    private static Class<? extends Container> inputType(Recipe recipe) {
        IForgeRecipe forge = recipe;
        if (forge.getType() == VanillaRecipeTypes.CRAFTING) {
            return CraftingContainer.class;
        }
        return recipe instanceof SmeltingRecipe ? Container.class : null;
    }

    private static boolean standard(Recipe recipe) {
        Class<?> type = recipe.getClass();
        return type == ShapedRecipe.class || type == ShapelessRecipe.class || standardSingleOrSmithing(type);
    }

    private static boolean standardSingleOrSmithing(Class<?> type) {
        return type == SmeltingRecipe.class;
    }

    private static int cookingSlots(Recipe recipe) {
        return recipe instanceof SmeltingRecipe ? 1 : 0;
    }

    private static Container container(Grid layout, Class<? extends Container> type) {
        NonNullList<ItemStack> stacks = NonNullList.create();
        for (JsonElement element : layout.stacks()) {
            stacks.add(element.isJsonNull() ? ItemStack.EMPTY : stack(element));
        }
        if (type == Container.class) {
            SimpleContainer furnace = new SimpleContainer(new net.minecraft.util.text.TextComponentString(""), stacks.size());
            for (int i = 0; i < stacks.size(); i++) {
                furnace.setInventorySlotContents(i, stacks.get(i));
            }
            return furnace;
        }
        return crafting(type, layout.width(), layout.height(), stacks);
    }

    private static void definition(ServerLevel level, Recipe recipe, JsonObject entry) {
        ResourceLocation id = recipe.getId();
        ResourceLocation path = new ResourceLocation(id.getNamespace(), "recipes/" + id.getPath() + ".json");
        try {
            JsonObject data = readDefinition(level, path);
            if (data != null && data.has("type") && recipe.getSerializer().getName().equals(new ResourceLocation(data.get("type").getAsString()))) {
                entry.add("definition", data);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static JsonObject readDefinition(ServerLevel level, ResourceLocation path) throws IOException {
        try (Resource resource = level.getServer().getResourceManager().getResource(path)) {
            return new JsonParser().parse(new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (FileNotFoundException missing) {
            return null;
        }
    }
}
