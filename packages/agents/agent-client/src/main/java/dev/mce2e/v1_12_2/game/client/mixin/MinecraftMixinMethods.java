package dev.mce2e.v1_12_2.game.client.mixin;

import net.minecraft.client.renderer.EntityRenderer;
import org.spongepowered.asm.mixin.injection.Redirect;

class MinecraftMixinMethods {
    @Redirect(method = "runGameLoop", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/EntityRenderer;updateCameraAndRender(FJ)V"))
    private void mce2e$render(EntityRenderer renderer, float partialTick, long endTime) {
        if (!FrameControl.skipRender(true, GameObservation::logStartup)) {
            renderer.updateCameraAndRender(partialTick, endTime);
            ClientBridge.frame();
        }
    }

    @Inject(method = "runGameLoop", at = @At("RETURN"))
    private void mce2e$present(CallbackInfo ci);

    @Inject(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/EntityRenderer;updateRenderer()V"))
    private void mce2e$sampleFreeze(CallbackInfo ci);
}
