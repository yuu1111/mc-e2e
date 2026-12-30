package dev.mce2e.client.mixin.v26_4_1;

import com.mojang.blaze3d.platform.ClipboardManager;
import dev.mce2e.client.display.HeadlessMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClipboardManager.class)
abstract class ClipboardManagerMixin {
    @Inject(method = "getClipboard", at = @At("HEAD"), cancellable = true)
    private void mce2e$suppressClipboardRead(CallbackInfoReturnable<String> cir) {
        if (HeadlessMode.requested()) {
            cir.setReturnValue("");
            cir.cancel();
        }
    }

    @Inject(method = "setClipboard", at = @At("HEAD"), cancellable = true)
    private void mce2e$suppressClipboardWrite(String contents, CallbackInfo ci) {
        if (HeadlessMode.requested()) {
            ci.cancel();
        }
    }
}
