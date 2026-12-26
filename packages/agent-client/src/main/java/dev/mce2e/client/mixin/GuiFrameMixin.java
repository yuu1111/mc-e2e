package dev.mce2e.client.mixin;

import dev.mce2e.client.RenderCapture;
import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
abstract class GuiFrameMixin {
    // An overlay can replace screen rendering without changing the current screen.
    @Inject(method = {"extractRenderState", "setScreen"}, at = @At("HEAD"))
    private void mce2e$clearFrame(CallbackInfo ci) {
        RenderCapture.begin(null);
    }
}
