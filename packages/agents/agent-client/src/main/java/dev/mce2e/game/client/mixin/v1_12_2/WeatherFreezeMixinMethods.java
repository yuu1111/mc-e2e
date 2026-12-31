package dev.mce2e.game.client.mixin.v1_12_2;

class WeatherFreezeMixinMethods {
    @ModifyVariable(method = "renderClouds(FIDDD)V", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float mce2e$weatherFraction(float partialTick);
}
