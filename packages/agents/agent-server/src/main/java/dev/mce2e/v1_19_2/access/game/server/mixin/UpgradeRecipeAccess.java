package dev.mce2e.v1_19_2.access.game.server.mixin;

import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.UpgradeRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(UpgradeRecipe.class)
public interface UpgradeRecipeAccess {
    @Accessor("base")
    Ingredient mce2e$base();
}
