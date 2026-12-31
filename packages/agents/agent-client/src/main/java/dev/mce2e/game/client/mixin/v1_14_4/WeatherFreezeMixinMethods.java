package dev.mce2e.game.client.mixin.v1_14_4;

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
