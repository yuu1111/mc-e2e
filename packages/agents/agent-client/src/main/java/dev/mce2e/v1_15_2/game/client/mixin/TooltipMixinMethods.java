package dev.mce2e.v1_15_2.game.client.mixin;

class TooltipMixinMethods {
    @Redirect(method = "renderTooltip(Ljava/util/List;II)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Font;drawInBatch("
                    + "Ljava/lang/String;FFIZLcom/mojang/math/Matrix4f;"
                    + "Lnet/minecraft/client/renderer/MultiBufferSource;ZII)I"))
    private int mce2e$tooltip(Font font, String text, float x, float y, int color, boolean shadow,
                               Matrix4f pose, MultiBufferSource buffers, boolean seeThrough, int background, int light) {
        if (DrawCapture.active()) {
            DrawCapture.text(pose, "tooltip", DrawCapture.string(text), Math.round(x), Math.round(y),
                    font.width(text), font.lineHeight);
        }
        return font.drawInBatch(text, x, y, color, shadow, pose, buffers, seeThrough, background, light);
    }
}
