package dev.mce2e.game.client.mixin.v1_15_2_forge;

import net.minecraftforge.fml.client.gui.GuiUtils;

@Mixin(value = GuiUtils.class, remap = false)
class TooltipMixinMethods {
    @Redirect(method = "drawHoveringText", remap = false,
            at = @At(value = "INVOKE", remap = true, target = "Lnet/minecraft/client/gui/Font;drawInBatch("
                    + "Ljava/lang/String;FFIZLcom/mojang/math/Matrix4f;"
                    + "Lnet/minecraft/client/renderer/MultiBufferSource;ZII)I"))
    private static int mce2e$tooltip(Font font, String text, float x, float y, int color, boolean shadow,
                                     Matrix4f pose, MultiBufferSource buffers, boolean seeThrough, int background, int light);
}
