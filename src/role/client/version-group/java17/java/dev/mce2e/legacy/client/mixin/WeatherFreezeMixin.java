package dev.mce2e.legacy.client.mixin;

import dev.mce2e.legacy.client.FrozenLevel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class WeatherFreezeMixin {
    @Shadow private ClientLevel level;
    @Shadow private int ticks;
    @Unique private int mce2e$damageTicks;

    // Pausing LevelRenderer.tick itself would also prevent stale block damage from expiring.
    @Inject(method = "tick", at = @At("HEAD"))
    private void mce2e$beginDamageTick(CallbackInfo ci) {
        ticks = mce2e$damageTicks;
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void mce2e$endDamageTick(CallbackInfo ci) {
        mce2e$damageTicks = ticks;
        if (level instanceof FrozenLevel frozen) {
            ticks = frozen.mce2e$weatherTicks();
        }
    }

    @Redirect(method = "destroyBlockProgress",
            at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/LevelRenderer;ticks:I"))
    private int mce2e$damageTime(LevelRenderer renderer) {
        return mce2e$damageTicks;
    }

    @ModifyVariable(method = {"renderClouds", "renderSnowAndRain"}, at = @At("HEAD"),
            argsOnly = true, ordinal = 0, require = 2)
    private float mce2e$weatherFraction(float partialTick) {
        return level instanceof FrozenLevel frozen && frozen.mce2e$paused() ? 0.0F : partialTick;
    }

    @Inject(method = "tickRain", at = @At("HEAD"), cancellable = true)
    private void mce2e$freezeRain(CallbackInfo ci) {
        if (level instanceof FrozenLevel frozen && frozen.mce2e$paused()) {
            ci.cancel();
        }
    }
}
