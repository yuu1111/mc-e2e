package dev.mce2e.game.client.mixin.v1_21_1_game;

import dev.mce2e.game.client.DrawCapture;
import dev.mce2e.game.client.ScreenshotService;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class RendererMixin {
    @Inject(method = "renderLevel", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lcom/mojang/blaze3d/vertex/PoseStack;FJZ"
                    + "Lnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;"
                    + "Lnet/minecraft/client/renderer/LightTexture;Lorg/joml/Matrix4f;)V"))
    private void mce2e$world(CallbackInfo ci) {
        ScreenshotService.world();
    }

    @Inject(method = "render", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/gui/GuiGraphics;flush()V"))
    private void mce2e$ui(float timer, long endTime, boolean normal, CallbackInfo ci) {
        DrawCapture.finish();
        ScreenshotService.ui(timer, normal);
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void mce2e$reset(CallbackInfo ci) {
        DrawCapture.begin(null);
    }
}
