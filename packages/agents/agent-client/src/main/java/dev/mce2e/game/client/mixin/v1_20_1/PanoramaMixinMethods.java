package dev.mce2e.game.client.mixin.v1_20_1;

class PanoramaMixinMethods {
    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float mce2e$freeze(float delta);
}
