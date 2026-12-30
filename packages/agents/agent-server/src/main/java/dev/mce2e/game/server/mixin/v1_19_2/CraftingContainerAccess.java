package dev.mce2e.game.server.mixin.v1_19_2;

import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.CraftingContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(CraftingContainer.class)
public interface CraftingContainerAccess {
    @Accessor("items")
    NonNullList<ItemStack> mce2e$items();
}
