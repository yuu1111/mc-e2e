package dev.mce2e.v1_15_2.game.client.mixin;

import org.spongepowered.asm.mixin.Unique;

class FontDrawMixinMethods {
    @Inject(method = "drawInternal(Ljava/lang/String;FFILcom/mojang/math/Matrix4f;Z)I", at = @At("HEAD"))
    private void mce2e$string(String text, float x, float y, int color, Matrix4f pose, boolean shadow,
                              CallbackInfoReturnable<Integer> ci) {
        if (DrawCapture.active() && text != null) {
            mce2e$text((Font) (Object) this, text, pose, x, y);
        }
    }

    @Unique
    private static void mce2e$text(Font font, String text, Matrix4f pose, float x, float y) {
        DrawCapture.text(pose, "text", DrawCapture.string(text), Math.round(x), Math.round(y),
                font.width(text), font.lineHeight);
    }
}
