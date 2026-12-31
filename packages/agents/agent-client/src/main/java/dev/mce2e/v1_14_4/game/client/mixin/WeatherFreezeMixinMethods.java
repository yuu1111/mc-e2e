package dev.mce2e.v1_14_4.game.client.mixin;

class WeatherFreezeMixinMethods {
    @ModifyVariable(method = "renderClouds", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float mce2e$weatherFraction(float partialTick) {
        return mce2e$freezeRain() ? 0.0F : partialTick;
    }

    @Unique
    private boolean mce2e$freezeRain() {
        return level instanceof FrozenLevel frozen && frozen.mce2e$paused();
    }
}
