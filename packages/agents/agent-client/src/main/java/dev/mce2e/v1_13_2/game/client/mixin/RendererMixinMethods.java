package dev.mce2e.v1_13_2.game.client.mixin;

class RendererMixinMethods {
    @Inject(method = "updateCameraAndRender(FJZ)V", at = @At("RETURN"))
    private void mce2e$ui(float timer, long endTime, boolean normal, CallbackInfo ci);

    @Inject(method = "updateCameraAndRender(FJZ)V", at = @At("HEAD"))
    private void mce2e$reset(CallbackInfo ci);
}
