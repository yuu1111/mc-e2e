package dev.mce2e.v1_21_1.entrypoint.game.client.mixin;

import net.minecraft.client.DeltaTracker;

class RendererMixinMethods {
    @Inject(method = "renderLevel", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;Z"
                    + "Lnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;"
                    + "Lnet/minecraft/client/renderer/LightTexture;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V"))
    private void mce2e$world(DeltaTracker timer, CallbackInfo ci);

    @Inject(method = "render", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/gui/GuiGraphics;flush()V"))
    private void mce2e$ui(DeltaTracker timer, boolean normal, CallbackInfo ci);
}
