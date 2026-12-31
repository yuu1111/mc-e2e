package dev.mce2e.game.client.mixin.v1_13_2;

class PanoramaMixinMethods {
    @Inject(method = "render(F)V", at = @At("HEAD"), cancellable = true)
    private void mce2e$skipBackground(CallbackInfo ci);

    @ModifyVariable(method = "render(F)V", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float mce2e$freeze(float delta);
}
