package dev.mce2e.v1_12_2.game.client.mixin;

class WeatherFreezeMixinMethods {
    @ModifyVariable(method = "renderClouds(FIDDD)V", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float mce2e$weatherFraction(float partialTick);
}
