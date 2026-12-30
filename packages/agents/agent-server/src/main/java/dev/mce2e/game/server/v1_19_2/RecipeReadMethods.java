package dev.mce2e.game.server.v1_19_2;

import dev.mce2e.game.server.mixin.CraftingContainerAccess;
import dev.mce2e.game.server.mixin.UpgradeRecipeAccess;
import net.minecraft.world.item.crafting.UpgradeRecipe;

class RecipeReadMethods {
    private static ItemStack resultItem(Recipe<?> recipe, ServerLevel level) {
        return recipe.getResultItem();
    }

    private static <C extends Container> ItemStack assemble(Recipe<C> recipe, C input, ServerLevel level) {
        return recipe.assemble(input);
    }

    private static void describeMatch(JsonObject entry, Recipe<?> recipe, Container input, boolean matched) {
        entry.addProperty("matched", matched);
        if (recipe instanceof UpgradeRecipe upgrade) {
            JsonObject accepts = new JsonObject();
            accepts.addProperty("base", ((UpgradeRecipeAccess) upgrade).mce2e$base().test(input.getItem(0)));
            accepts.addProperty("addition", upgrade.isAdditionIngredient(input.getItem(1)));
            entry.add("accepts", accepts);
        }
    }

    private static CraftingContainer crafting(Class<?> type, int width, int height, NonNullList<ItemStack> stacks) {
        if (type != CraftingContainer.class) {
            return null;
        }
        CraftingContainer input = new CraftingContainer(null, width, height);
        NonNullList<ItemStack> items = ((CraftingContainerAccess) input).mce2e$items();
        for (int i = 0; i < stacks.size(); i++) {
            items.set(i, stacks.get(i));
        }
        return input;
    }

    private static boolean standardSingleOrSmithing(Class<?> type) {
        return type == StonecutterRecipe.class || type == UpgradeRecipe.class;
    }

    private static int fixedSlots(Recipe<?> recipe) {
        return recipe instanceof UpgradeRecipe ? 2 : cookingSlots(recipe);
    }
}
