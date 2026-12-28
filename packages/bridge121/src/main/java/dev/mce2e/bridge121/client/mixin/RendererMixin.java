package dev.mce2e.bridge121.client.mixin;

import dev.mce2e.bridge121.client.DrawCapture;
import dev.mce2e.bridge121.client.ScreenshotService;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class RendererMixin {
    @Inject(method = "renderLevel", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;Z"
                    + "Lnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;"
                    + "Lnet/minecraft/client/renderer/LightTexture;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V"))
    private void mce2e$world(DeltaTracker timer, CallbackInfo ci) {
        ScreenshotService.world();
    }

    @Inject(method = "render", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/gui/GuiGraphics;flush()V"))
    private void mce2e$ui(DeltaTracker timer, boolean normal, CallbackInfo ci) {
        DrawCapture.finish();
        ScreenshotService.ui(timer, normal);
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void mce2e$reset(DeltaTracker timer, boolean normal, CallbackInfo ci) {
        DrawCapture.begin(null);
    }
}
