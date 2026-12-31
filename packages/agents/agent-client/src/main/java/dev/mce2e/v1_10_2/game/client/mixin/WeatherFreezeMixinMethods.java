package dev.mce2e.v1_10_2.game.client.mixin;

class WeatherFreezeMixinMethods {
    @ModifyVariable(method = "renderClouds(FI)V", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float mce2e$weatherFraction(float partialTick);
}
