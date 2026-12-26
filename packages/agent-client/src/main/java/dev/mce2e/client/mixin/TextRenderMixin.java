package dev.mce2e.client.mixin;

import dev.mce2e.client.RenderCapture;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix3x2fc;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GuiTextRenderState.class)
abstract class TextRenderMixin {
    @Shadow @Final private FormattedCharSequence text;
    @Shadow @Final public Matrix3x2fc pose;
    @Shadow @Final private int x;
    @Shadow @Final private int y;
    @Shadow private ScreenRectangle bounds;

    // ensurePrepared may run repeatedly; only the first call computes the clipped bounds.
    @Inject(method = "ensurePrepared", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
            target = "Lnet/minecraft/client/renderer/state/gui/GuiTextRenderState;bounds:Lnet/minecraft/client/gui/navigation/ScreenRectangle;",
            shift = At.Shift.AFTER))
    private void mce2e$captureText(CallbackInfoReturnable<Font.PreparedText> ci) {
        RenderCapture.capture(text, pose, x, y, bounds);
    }
}
