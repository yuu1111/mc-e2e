package dev.mce2e.game.client.mixin.v1_21_1_entry;

class ScreenMixinMethods {
    @Inject(method = "renderBlurredBackground", at = @At("HEAD"), cancellable = true)
    private void mce2e$blur(CallbackInfo ci) {
        if (ScreenshotService.replaying()) {
            ci.cancel();
        }
    }
}
