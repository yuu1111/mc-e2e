package dev.mce2e.v1_21_1.entrypoint.game.client.mixin;

class ScreenMixinMethods {
    @Inject(method = "renderBlurredBackground", at = @At("HEAD"), cancellable = true)
    private void mce2e$blur(CallbackInfo ci) {
        if (ScreenshotService.replaying()) {
            ci.cancel();
        }
    }
}
