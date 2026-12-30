package dev.mce2e.game.client.mixin.v1_20_1;

import dev.mce2e.game.client.FrozenLevel;

class MinecraftMixinMethods {
    @Inject(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;tick()V"))
    private void mce2e$sampleFreeze(CallbackInfo ci) {
        if (Minecraft.getInstance().level instanceof FrozenLevel frozen) {
            frozen.mce2e$beginTick();
        }
    }

    @org.spongepowered.asm.mixin.injection.Redirect(method = "runTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;render(FJZ)V"))
    private void mce2e$render(net.minecraft.client.renderer.GameRenderer renderer,
                              float partialTick, long endTime, boolean normal) {
        if (!FrameControl.skipRender(normal, GameObservation::logStartup)) {
            renderer.render(partialTick, endTime, normal);
            ClientBridge.frame();
        }
    }
}
