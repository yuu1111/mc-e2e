package dev.mce2e.v26_4_1.client.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractContainerScreen.class)
public interface SlotAccess {
    @Invoker("getHoveredSlot") SlotWidget mce2e$getHoveredSlot();
}
