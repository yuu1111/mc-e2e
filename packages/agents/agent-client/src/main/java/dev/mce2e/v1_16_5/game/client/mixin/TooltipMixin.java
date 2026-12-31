package dev.mce2e.v1_16_5.game.client.mixin;

import com.mojang.math.Matrix4f;
import dev.mce2e.game.client.DrawCapture;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Screen.class)
abstract class TooltipMixin {
    @Redirect(method = "renderTooltip(Lcom/mojang/blaze3d/vertex/PoseStack;Ljava/util/List;II)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Font;drawInBatch("
                    + "Lnet/minecraft/util/FormattedCharSequence;FFIZLcom/mojang/math/Matrix4f;"
                    + "Lnet/minecraft/client/renderer/MultiBufferSource;ZII)I"))
    private int mce2e$tooltip(Font font, FormattedCharSequence text, float x, float y, int color, boolean shadow,
                               Matrix4f pose, MultiBufferSource buffers, boolean seeThrough, int background, int light) {
        if (DrawCapture.active()) {
            DrawCapture.text(pose, "tooltip", DrawCapture.string(text), Math.round(x), Math.round(y),
                    font.width(text), font.lineHeight);
        }
        return font.drawInBatch(text, x, y, color, shadow, pose, buffers, seeThrough, background, light);
    }
}
