package dev.mce2e.game.client.mixin.v1_14_4;

import dev.mce2e.game.client.FrozenLevel;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

class RendererMixinMethods {
    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void mce2e$world(CallbackInfo ci);

    @Inject(method = "tickRain", at = @At("HEAD"), cancellable = true)
    private void mce2e$freezeRain(CallbackInfo ci) {
        if (Minecraft.getInstance().level instanceof FrozenLevel frozen && frozen.mce2e$paused()) {
            ci.cancel();
        }
    }

    @ModifyVariable(method = "renderSnowAndRain", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float mce2e$rainFraction(float partialTick) {
        return Minecraft.getInstance().level instanceof FrozenLevel frozen && frozen.mce2e$paused()
                ? 0.0F : partialTick;
    }

    @Redirect(method = "renderSnowAndRain", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/renderer/GameRenderer;tick:I"))
    private int mce2e$rainTime(GameRenderer renderer) {
        return ((FrozenLevel) Minecraft.getInstance().level).mce2e$weatherTicks();
    }
}
