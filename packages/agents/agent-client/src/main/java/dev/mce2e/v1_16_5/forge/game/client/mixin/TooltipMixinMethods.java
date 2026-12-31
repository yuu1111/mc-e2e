package dev.mce2e.v1_16_5.forge.game.client.mixin;

class TooltipMixinMethods {
    @Redirect(method = "renderToolTip(Lcom/mojang/blaze3d/vertex/PoseStack;Ljava/util/List;IILnet/minecraft/client/gui/Font;)V",
            remap = false, at = @At(value = "INVOKE", remap = true, target = "Lnet/minecraft/client/gui/Font;drawInBatch("
                    + "Lnet/minecraft/util/FormattedCharSequence;FFIZLcom/mojang/math/Matrix4f;"
                    + "Lnet/minecraft/client/renderer/MultiBufferSource;ZII)I"))
    private int mce2e$tooltip(Font font, FormattedCharSequence text, float x, float y, int color, boolean shadow,
                               Matrix4f pose, MultiBufferSource buffers, boolean seeThrough, int background, int light);
}
