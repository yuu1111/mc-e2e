package dev.mce2e.legacy.client.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;

@Mixin(GameRenderer.class)
class ScreenMixin {
    @Inject(method = "render", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/Minecraft;getOverlay()Lnet/minecraft/client/gui/screens/Overlay;"))
    private void mce2e$begin(CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getOverlay() == null) {
            DrawCapture.begin(mc.screen);
        }
    }
}
