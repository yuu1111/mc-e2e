package dev.mce2e.bridge120.client.mixin;

import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(TitleScreen.class)
public interface TitleAccess {
    @Accessor("fading") boolean mce2e$fading();
    @Accessor("fadeInStart") long mce2e$fadeInStart();
}
