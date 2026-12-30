package dev.mce2e.game.client.mixin.v1_21_1_game;

import dev.mce2e.game.client.DrawCapture;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTextTooltip;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientTextTooltip.class)
abstract class TooltipMixin {
    @Shadow @Final private FormattedCharSequence text;

    @Inject(method = "renderText", at = @At("HEAD"))
    private void mce2e$text(Font font, int x, int y, Matrix4f pose, MultiBufferSource.BufferSource buffers, CallbackInfo ci) {
        if (DrawCapture.active()) {
            DrawCapture.text(pose, "tooltip", DrawCapture.string(text), x, y, font.width(text), font.lineHeight);
        }
    }
}
