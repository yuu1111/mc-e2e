package dev.mce2e.v1_20_1.game.client.mixin;

class PanoramaMixinMethods {
    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float mce2e$freeze(float delta);
}
