package dev.mce2e.v1_14_4.forge.game.client.mixin;

@Mixin(value = net.minecraftforge.fml.client.config.GuiUtils.class, remap = false)
class TooltipMixinMethods {
    @Redirect(method = "drawHoveringText", remap = false, at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/client/gui/Font;drawShadow(Ljava/lang/String;FFI)I"))
    private static int mce2e$tooltip(Font font, String text, float x, float y, int color);
}
