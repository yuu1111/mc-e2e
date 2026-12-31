package dev.mce2e.game.client.mixin.v1_14_4;

class TooltipMixinMethods {
    @Redirect(method = "renderTooltip(Ljava/util/List;II)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Font;drawShadow(Ljava/lang/String;FFI)I"))
    private int mce2e$tooltip(Font font, String text, float x, float y, int color) {
        if (DrawCapture.active()) {
            DrawCapture.text("tooltip", DrawCapture.string(text), Math.round(x), Math.round(y),
                    font.width(text), font.lineHeight);
        }
        return font.drawShadow(text, x, y, color);
    }
}
