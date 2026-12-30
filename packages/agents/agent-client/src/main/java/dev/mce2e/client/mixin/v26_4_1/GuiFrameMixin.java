package dev.mce2e.client.mixin.v26_4_1;

import dev.mce2e.client.ui.RenderCapture;
import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
abstract class GuiFrameMixin {
    @Inject(method = {"extractRenderState", "setScreen"}, at = @At("HEAD"))
    private void mce2e$clearFrame(CallbackInfo ci) {
        RenderCapture.begin(null);
    }
}
