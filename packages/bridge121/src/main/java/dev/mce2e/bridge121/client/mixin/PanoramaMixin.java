package dev.mce2e.bridge121.client.mixin;

import dev.mce2e.bridge121.client.ScreenshotService;
import net.minecraft.client.renderer.PanoramaRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PanoramaRenderer.class)
abstract class PanoramaMixin {
    @Shadow private float spin;

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void mce2e$skipBackground(CallbackInfo ci) {
        if (ScreenshotService.replaying()) {
            ci.cancel();
        }
    }

    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private float mce2e$freeze(float delta) {
        if (!ScreenshotService.freeze()) {
            return delta;
        }
        spin = 0;
        return 0;
    }
}
