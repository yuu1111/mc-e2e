package dev.mce2e.legacy.client.mixin;

class MinecraftMixin {
    @org.spongepowered.asm.mixin.injection.Redirect(method = "runTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;render(FJZ)V"))
    private void mce2e$render(net.minecraft.client.renderer.GameRenderer renderer,
                              float partialTick, long endTime, boolean normal) {
        if (!FrameControl.skipRender(normal, LegacyObservation::logStartup)) {
            renderer.render(partialTick, endTime, normal);
            ClientBridge.frame();
        }
    }
}
