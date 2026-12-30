package dev.mce2e.client.mixin.v26_4_1;

import dev.mce2e.client.ui.RenderCapture;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiRenderState.class)
abstract class DrawCommandMixin {
    @Inject(method = "addGuiElement", at = @At("HEAD"))
    private void mce2e$captureDraw(GuiElementRenderState state, CallbackInfo ci) {
        RenderCapture.draw(state);
    }
}
