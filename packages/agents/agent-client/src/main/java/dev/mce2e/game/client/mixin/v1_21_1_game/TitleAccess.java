package dev.mce2e.game.client.mixin.v1_21_1_game;

import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(TitleScreen.class)
public interface TitleAccess {
    @Accessor("fading") boolean mce2e$fading();
}
