package dev.mce2e.game.client.mixin.v1_11_2;

import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.util.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GuiMainMenu.class)
public interface TitleAccess {
    @Accessor("backgroundTexture") ResourceLocation mce2e$backgroundTexture();
}
