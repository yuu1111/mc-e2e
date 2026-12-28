package dev.mce2e.bridge121.client.mixin;

import dev.mce2e.bridge121.client.ClientBridge;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @Inject(method = "tick", at = @At("RETURN"))
    private void mce2e$tick(CallbackInfo ci) {
        ClientBridge.tick();
    }

    @org.spongepowered.asm.mixin.injection.Redirect(method = "runTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;render(Lnet/minecraft/client/DeltaTracker;Z)V"))
    private void mce2e$render(net.minecraft.client.renderer.GameRenderer renderer,
                              net.minecraft.client.DeltaTracker timer, boolean normal) {
        if (!dev.mce2e.client.FrameControl.skipRender(normal)) {
            renderer.render(timer, normal);
            ClientBridge.frame();
        }
    }

    @Inject(method = "runTick", at = @At("RETURN"))
    private void mce2e$present(boolean render, CallbackInfo ci) {
        dev.mce2e.client.FrameControl.presented();
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void mce2e$keepMining(boolean attacking, CallbackInfo ci) {
        if (dev.mce2e.bridge121.client.Gameplay.mining()) ci.cancel();
    }

    @Inject(method = "destroy", at = @At("HEAD"))
    private void mce2e$destroy(CallbackInfo ci) {
        ClientBridge.stop();
    }
}
