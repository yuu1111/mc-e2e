package dev.mce2e.v1_15_2.game.client.mixin;

import dev.mce2e.game.client.FrozenLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Level.class)
abstract class LevelClockMixin {
    @Inject(method = "tickTime", at = @At("HEAD"), cancellable = true)
    private void mce2e$freezeClock(CallbackInfo ci) {
        if (this instanceof FrozenLevel level && level.mce2e$paused()) {
            ci.cancel();
        }
    }
}
