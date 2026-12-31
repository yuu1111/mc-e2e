package dev.mce2e.v26_4_1.client.mixin;

import com.mojang.blaze3d.platform.MessageBox;
import dev.mce2e.client.display.HeadlessMode;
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
            if (ci.isCancelled()) {
                HeadlessMode.recordCancellation(message);
            }
        }
    }

    @Inject(method = "errorWithContinue", at = @At("HEAD"), cancellable = true)
    private static void mce2e$suppressErrorWithContinue(String message, CallbackInfoReturnable<Boolean> cir) {
        if (HeadlessMode.requested()) {
            cir.setReturnValue(false);
            if (cir.isCancelled()) {
                HeadlessMode.recordCancellation(message);
            }
        }
    }

    @Inject(method = "error", at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/sdl/SDLMessageBox;SDL_ShowSimpleMessageBox(ILjava/lang/CharSequence;Ljava/lang/CharSequence;J)Z"),
            require = 1)
    private static void mce2e$guardError(String message, CallbackInfo ci) {
        HeadlessMode.guardOsDispatch("MessageBox.error");
    }

    @Inject(method = "errorWithContinue", at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/sdl/SDLMessageBox;SDL_ShowMessageBox(Lorg/lwjgl/sdl/SDL_MessageBoxData;Ljava/nio/IntBuffer;)Z"),
            require = 1)
    private static void mce2e$guardContinue(String message, CallbackInfoReturnable<Boolean> cir) {
        HeadlessMode.guardOsDispatch("MessageBox.errorWithContinue");
    }

    @Inject(method = "<clinit>", at = @At("RETURN"))
    private static void mce2e$markMixin(CallbackInfo ci) {
        HeadlessMode.markMessageBoxMixinActive();
    }

}
