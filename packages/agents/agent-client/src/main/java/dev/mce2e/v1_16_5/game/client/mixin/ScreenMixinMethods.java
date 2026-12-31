package dev.mce2e.v1_16_5.game.client.mixin;

class ScreenMixinMethods {
    @Inject(method = "render", at = @At(value = "FIELD", ordinal = 0,
            target = "Lnet/minecraft/client/Minecraft;overlay:Lnet/minecraft/client/gui/screens/Overlay;"))
    private void mce2e$begin(CallbackInfo ci);
}
