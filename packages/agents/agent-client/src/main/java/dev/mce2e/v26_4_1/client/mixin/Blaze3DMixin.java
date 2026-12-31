package dev.mce2e.v26_4_1.client.mixin;

import com.mojang.blaze3d.Blaze3D;
import dev.mce2e.client.display.HeadlessMode;
import java.net.URI;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Blaze3D.class)
abstract class Blaze3DMixin {
    @Inject(method = "openUri", at = @At("HEAD"), cancellable = true)
    private static void mce2e$suppressOpenUri(URI uri, CallbackInfo ci) {
        if (HeadlessMode.requested()) {
            ci.cancel();
            if (ci.isCancelled()) {
                HeadlessMode.recordCancellation(uri);
            }
        }
    }

    @Inject(method = "openUri", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/TracingExecutor;execute(Ljava/lang/Runnable;)V"), require = 1)
    private static void mce2e$guardUrlSubmission(URI uri, CallbackInfo ci) {
        HeadlessMode.guardOsDispatch("Blaze3D.openUri");
    }

    @Inject(method = "<clinit>", at = @At("RETURN"))
    private static void mce2e$markMixin(CallbackInfo ci) {
        HeadlessMode.markUrlMixinActive();
    }

}
