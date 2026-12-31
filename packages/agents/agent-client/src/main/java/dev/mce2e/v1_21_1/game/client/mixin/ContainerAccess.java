package dev.mce2e.v1_21_1.game.client.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractContainerScreen.class)
public interface ContainerAccess {
    @Accessor("hoveredSlot") Slot mce2e$hoveredSlot();
    @Accessor("leftPos") int mce2e$leftPos();
    @Accessor("topPos") int mce2e$topPos();
}
