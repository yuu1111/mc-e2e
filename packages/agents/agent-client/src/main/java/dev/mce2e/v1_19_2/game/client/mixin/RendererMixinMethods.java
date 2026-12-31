package dev.mce2e.v1_19_2.game.client.mixin;

class RendererMixinMethods {
    @Inject(method = "renderLevel", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lcom/mojang/blaze3d/vertex/PoseStack;FJZ"
                    + "Lnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;"
                    + "Lnet/minecraft/client/renderer/LightTexture;Lcom/mojang/math/Matrix4f;)V"))
    private void mce2e$world(CallbackInfo ci);

    @Inject(method = "render", at = @At("RETURN"))
    private void mce2e$ui(float timer, long endTime, boolean normal, CallbackInfo ci);
}
