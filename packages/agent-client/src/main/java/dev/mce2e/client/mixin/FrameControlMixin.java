package dev.mce2e.client.mixin;

import dev.mce2e.client.FrameControl;
import net.minecraft.client.FramerateLimiter;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class FrameControlMixin {
    @Inject(method = "renderFrame(Z)V", at = @At("HEAD"), cancellable = true)
    private void mce2e$gateRender(boolean normalTick, CallbackInfo ci) {
        if (FrameControl.skipRender(normalTick)) {
            // Cancelling renderFrame bypasses the normal FPS limiter and would spin the event loop.
            FramerateLimiter.limitDisplayFPS(60);
            ci.cancel();
        }
    }
}
