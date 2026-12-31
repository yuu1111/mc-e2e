package dev.mce2e.v26_4_1.client.mixin;

import dev.mce2e.client.input.Gameplay;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class MiningMixin {
    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void mce2e$keepMiningTarget(boolean attacking, CallbackInfo ci) {
        if (Gameplay.mining()) {
            ci.cancel();
        }
    }
}
