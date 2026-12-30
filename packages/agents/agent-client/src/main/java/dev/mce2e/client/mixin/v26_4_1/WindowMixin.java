package dev.mce2e.client.mixin.v26_4_1;

import com.mojang.blaze3d.platform.Window;
import dev.mce2e.client.display.HeadlessMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Window.class)
abstract class WindowMixin {
    @Inject(method = "show", at = @At("HEAD"), cancellable = true)
    private void mce2e$suppressShowInHeadless(CallbackInfo ci) {
        if (HeadlessMode.requested()) {
            HeadlessMode.markShowSuppressed();
            ci.cancel();
        }
    }

    @ModifyConstant(method = "createWindow", constant = @Constant(longValue = 8232L))
    private long mce2e$notFocusableFlag(long original) {
        return HeadlessMode.requested() ? original | 0x80000000L : original;
    }
}
