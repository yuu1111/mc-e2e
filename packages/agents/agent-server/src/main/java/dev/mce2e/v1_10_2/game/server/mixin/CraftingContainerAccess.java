package dev.mce2e.v1_10_2.game.server.mixin;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.CraftingContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(CraftingContainer.class)
public interface CraftingContainerAccess {
    @Accessor("items")
    ItemStack[] mce2e$items();
}
