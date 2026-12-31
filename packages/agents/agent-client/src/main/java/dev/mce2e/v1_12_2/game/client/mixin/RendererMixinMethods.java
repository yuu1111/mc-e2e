package dev.mce2e.v1_12_2.game.client.mixin;

import dev.mce2e.game.client.LwjglInput;

class RendererMixinMethods {
    @Inject(method = "updateCameraAndRender(FJ)V", at = @At("RETURN"))
    private void mce2e$ui(float timer, long endTime, CallbackInfo ci) {
        DrawCapture.finish();
        ScreenshotService.ui(timer, true);
    }

    @Inject(method = "updateCameraAndRender(FJ)V", at = @At("HEAD"))
    private void mce2e$reset(CallbackInfo ci);

    @Redirect(method = "updateCameraAndRender(FJ)V",
            at = @At(value = "INVOKE", remap = false, target = "Lorg/lwjgl/input/Mouse;getX()I"))
    private int mce2e$mouseX() {
        return LwjglInput.mouseX();
    }

    @Redirect(method = "updateCameraAndRender(FJ)V",
            at = @At(value = "INVOKE", remap = false, target = "Lorg/lwjgl/input/Mouse;getY()I"))
    private int mce2e$mouseY() {
        return LwjglInput.mouseY();
    }
}
