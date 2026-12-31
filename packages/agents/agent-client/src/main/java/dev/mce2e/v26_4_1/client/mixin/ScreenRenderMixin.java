package dev.mce2e.v26_4_1.client.mixin;

import dev.mce2e.client.ui.RenderCapture;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
abstract class ScreenRenderMixin {
    @Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At("HEAD"))
    private void mce2e$beginScreen(CallbackInfo ci) {
        RenderCapture.begin((Screen) (Object) this);
    }

    @Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At("RETURN"))
    private void mce2e$endScreen(CallbackInfo ci) {
        RenderCapture.end();
    }
}
