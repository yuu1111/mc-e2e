package dev.mce2e.legacy.window.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.mce2e.legacy.window.HiddenWindow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InputConstants.class)
abstract class InputConstantsMixin {
    @Inject(method = "grabOrReleaseMouse", at = @At("HEAD"), cancellable = true)
    private static void mce2e$skipCursorChange(CallbackInfo ci) {
        if (HiddenWindow.requested()) {
            ci.cancel();
        }
    }
}
