package dev.mce2e.legacy.client.mixin;

class ScreenMixin {
    @Inject(method = "renderBlurredBackground", at = @At("HEAD"), cancellable = true)
    private void mce2e$blur(CallbackInfo ci) {
        if (ScreenshotService.replaying()) {
            ci.cancel();
        }
    }
}
