package dev.mce2e.v1_13_2.game.client.mixin;

import net.minecraft.client.gui.GuiMainMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GuiMainMenu.class)
public interface TitleAccess {
    @Accessor("widthCopyright") int mce2e$copyrightWidth();
}
