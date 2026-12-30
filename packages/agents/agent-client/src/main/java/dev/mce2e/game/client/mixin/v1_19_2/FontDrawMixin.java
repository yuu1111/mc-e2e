package dev.mce2e.game.client.mixin.v1_19_2;

import com.mojang.math.Matrix4f;
import dev.mce2e.game.client.DrawCapture;
import net.minecraft.client.gui.Font;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Font.class)
abstract class FontDrawMixin {
    @Inject(method = "drawInternal(Ljava/lang/String;FFILcom/mojang/math/Matrix4f;ZZ)I", at = @At("HEAD"))
    private void mce2e$string(String text, float x, float y, int color, Matrix4f pose, boolean shadow, boolean bidi,
                              CallbackInfoReturnable<Integer> ci) {
        if (DrawCapture.active() && text != null) {
            Font font = (Font) (Object) this;
            DrawCapture.text(pose, "text", text, Math.round(x), Math.round(y), font.width(text), font.lineHeight);
        }
    }

    @Inject(method = "drawInternal(Lnet/minecraft/util/FormattedCharSequence;FFILcom/mojang/math/Matrix4f;Z)I",
            at = @At("HEAD"))
    private void mce2e$text(FormattedCharSequence text, float x, float y, int color, Matrix4f pose, boolean shadow,
                            CallbackInfoReturnable<Integer> ci) {
        if (DrawCapture.active() && text != null) {
            Font font = (Font) (Object) this;
            DrawCapture.text(pose, "text", DrawCapture.string(text), Math.round(x), Math.round(y),
                    font.width(text), font.lineHeight);
        }
    }
}
