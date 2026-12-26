package dev.mce2e.client.mixin;

import dev.mce2e.client.Gameplay;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class MiningMixin {
    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void mce2e$keepMiningTarget(boolean attacking, CallbackInfo ci) {
        // Without a captured mouse vanilla would abort this dig or redirect it to the crosshair.
        if (Gameplay.mining()) ci.cancel();
    }
}
