package dev.mce2e.client.mixin.v26_4_1;

import dev.mce2e.client.display.HeadlessMode;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
    @Inject(method = "grabMouse", at = @At("HEAD"), cancellable = true)
    private void mce2e$suppressGrabMouse(CallbackInfo ci) {
        if (HeadlessMode.requested()) {
            ci.cancel();
        }
    }

    @Inject(method = "releaseMouse", at = @At("HEAD"), cancellable = true)
    private void mce2e$suppressReleaseMouse(CallbackInfo ci) {
        if (HeadlessMode.requested()) {
            ci.cancel();
        }
    }
    @Inject(method = "<clinit>", at = @At("RETURN"))
    private static void mce2e$markMixin(CallbackInfo ci) {
        HeadlessMode.markMouseHandlerMixinActive();
    }

}
