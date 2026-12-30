package dev.mce2e.client.fabricmixin.v26_4_1;

import dev.mce2e.client.McE2EClient;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class RenderStageMixin {
    @Inject(method = "render()V", at = @At("HEAD"))
    private void mce2e$beginFrame(CallbackInfo ci) {
        McE2EClient.beginFrame();
    }

    @Inject(method = "renderLevel()V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;render3dHud("
                    + "Lnet/minecraft/client/renderer/state/level/CameraRenderState;"
                    + "Lnet/minecraft/client/renderer/state/level/PlayerRenderState;"
                    + "Lnet/minecraft/client/renderer/state/OptionsRenderState;Z)V"))
    private void mce2e$afterLevel(CallbackInfo ci) {
        McE2EClient.afterLevel();
    }

    @Inject(method = "render()V", at = @At("RETURN"))
    private void mce2e$endFrame(CallbackInfo ci) {
        McE2EClient.endFrame();
    }
}
