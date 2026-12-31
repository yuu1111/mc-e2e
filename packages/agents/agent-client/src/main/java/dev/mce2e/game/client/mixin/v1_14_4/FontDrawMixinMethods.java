package dev.mce2e.game.client.mixin.v1_14_4;

class FontDrawMixinMethods {
    @Inject(method = "drawInternal(Ljava/lang/String;FFIZ)I", at = @At("HEAD"))
    private void mce2e$string(String text, float x, float y, int color, boolean shadow,
                              CallbackInfoReturnable<Integer> ci) {
        if (DrawCapture.active() && text != null) {
            mce2e$text((Font) (Object) this, text, x, y);
        }
    }

    @Unique
    private static void mce2e$text(Font font, String text, float x, float y) {
        DrawCapture.text("text", DrawCapture.string(text), Math.round(x), Math.round(y),
                font.width(text), font.lineHeight);
    }
}
