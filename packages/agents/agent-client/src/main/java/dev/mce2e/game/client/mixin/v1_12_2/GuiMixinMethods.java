package dev.mce2e.game.client.mixin.v1_12_2;

class GuiMixinMethods {
    @Inject(method = "renderVignette(FLnet/minecraft/client/gui/ScaledResolution;)V", at = @At("HEAD"), cancellable = true)
    private void mce2e$skipWorldTint(CallbackInfo ci);
}
