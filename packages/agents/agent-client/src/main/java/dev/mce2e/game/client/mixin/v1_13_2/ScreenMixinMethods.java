package dev.mce2e.game.client.mixin.v1_13_2;

class ScreenMixinMethods {
    @Inject(method = "updateCameraAndRender(FJZ)V", at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraftforge/client/ForgeHooksClient;drawScreen(Lnet/minecraft/client/gui/GuiScreen;IIF)V"))
    private void mce2e$begin(CallbackInfo ci) {
        DrawCapture.begin(Minecraft.getInstance().screen);
    }
}
