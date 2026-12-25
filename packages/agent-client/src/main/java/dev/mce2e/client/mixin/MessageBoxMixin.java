package dev.mce2e.client.mixin;

import com.mojang.blaze3d.platform.MessageBox;
import dev.mce2e.client.HeadlessMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MessageBox.class)
abstract class MessageBoxMixin {
    @Inject(method = "error", at = @At("HEAD"), cancellable = true)
    private static void mce2e$suppressError(String message, CallbackInfo ci) {
        if (HeadlessMode.requested()) {
            ci.cancel();
        }
    }

    @Inject(method = "errorWithContinue", at = @At("HEAD"), cancellable = true)
    private static void mce2e$suppressErrorWithContinue(String message, CallbackInfoReturnable<Boolean> cir) {
        if (HeadlessMode.requested()) {
            cir.setReturnValue(false);
            cir.cancel();
        }
    }
    @Inject(method = "<clinit>", at = @At("RETURN"))
    private static void mce2e$markMixin(CallbackInfo ci) {
        HeadlessMode.markMessageBoxMixinActive();
    }

}