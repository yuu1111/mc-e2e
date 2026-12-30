package dev.mce2e.client.mixin.v26_4_1;

import dev.mce2e.client.observation.FrameControl;
import dev.mce2e.client.observation.StartupLog;
import net.minecraft.client.FramerateLimiter;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class FrameControlMixin {
    @Inject(method = "renderFrame(Z)V", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lcom/mojang/renderpearl/api/device/GpuSurface;present()V"))
    private void mce2e$presented(boolean normalTick, CallbackInfo ci) {
        FrameControl.presented(StartupLog::mark);
    }

    @Inject(method = "onGameLoadFinished", at = @At("HEAD"))
    private void mce2e$resourcesReady(CallbackInfo ci) {
        FrameControl.resourcesReady(StartupLog::mark);
    }

    @Inject(method = "renderFrame(Z)V", at = @At("HEAD"), cancellable = true)
    private void mce2e$gateRender(boolean normalTick, CallbackInfo ci) {
        if (FrameControl.skipRender(normalTick, StartupLog::mark)) {
            FramerateLimiter.limitDisplayFPS(60);
            ci.cancel();
        }
    }
}
