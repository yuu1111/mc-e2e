package dev.mce2e.legacy.client.mixin;

class PanoramaMixin {
    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float mce2e$freeze(float delta) {
        if (!ScreenshotService.freeze()) {
            return delta;
        }
        spin = 0;
        return 0;
    }
}
