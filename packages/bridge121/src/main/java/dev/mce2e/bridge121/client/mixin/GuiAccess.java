package dev.mce2e.bridge121.client.mixin;

import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Gui.class)
public interface GuiAccess {
    @Accessor("toolHighlightTimer") int mce2e$toolHighlightTimer();
}
