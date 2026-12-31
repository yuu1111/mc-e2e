package dev.mce2e.game.client.mixin.v1_11_2;

import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GuiContainer.class)
public interface ContainerAccess {
    @Accessor("theSlot") Slot mce2e$hoveredSlot();
    @Accessor("guiLeft") int mce2e$leftPos();
    @Accessor("guiTop") int mce2e$topPos();
}
