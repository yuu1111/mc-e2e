package dev.mce2e.client.mixin.v26_4_1;

import dev.mce2e.client.ui.RenderCapture;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiRenderState.class)
abstract class PictureRenderMixin {
    @Inject(method = "addPicturesInPictureState", at = @At("HEAD"))
    private void mce2e$picture(PictureInPictureRenderState state, CallbackInfo ci) {
        RenderCapture.picture(state);
    }
}
