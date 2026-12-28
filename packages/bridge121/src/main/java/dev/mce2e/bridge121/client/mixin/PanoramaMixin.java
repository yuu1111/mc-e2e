package dev.mce2e.bridge121.client.mixin;

import dev.mce2e.bridge121.client.ScreenshotService;
import net.minecraft.client.renderer.PanoramaRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(PanoramaRenderer.class)
abstract class PanoramaMixin {
    @Shadow private float spin;

    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private float mce2e$freeze(float delta) {
        if (!ScreenshotService.freeze()) return delta;
        spin = 0;
        return 0;
    }
}
