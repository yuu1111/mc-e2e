package dev.mce2e.v1_12_2.game.client.mixin;

import dev.mce2e.game.client.ScreenshotService;
import net.minecraft.client.gui.GuiMainMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(GuiMainMenu.class)
abstract class PanoramaMixin {
    @Shadow private float panoramaTimer;

    @Inject(method = "renderSkybox", at = @At("HEAD"), cancellable = true)
    private void mce2e$skipBackground(CallbackInfo ci) {
        if (ScreenshotService.replaying()) {
            ci.cancel();
        }
    }

    @Redirect(method = "drawPanorama", require = 2, at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/gui/GuiMainMenu;panoramaTimer:F"))
    private float mce2e$freeze(GuiMainMenu menu) {
        return ScreenshotService.freeze() ? 0.0F : panoramaTimer;
    }
}
