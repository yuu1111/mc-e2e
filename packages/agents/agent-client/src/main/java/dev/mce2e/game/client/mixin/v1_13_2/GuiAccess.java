package dev.mce2e.game.client.mixin.v1_13_2;

import net.minecraft.client.gui.GuiIngame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GuiIngame.class)
public interface GuiAccess {
    @Accessor("remainingHighlightTicks") int mce2e$toolHighlightTimer();
    @Accessor("prevVignetteBrightness") void mce2e$setVignette(float brightness);
}
