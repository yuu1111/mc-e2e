package dev.mce2e.client.mixin;

import dev.mce2e.client.RenderCapture;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiGraphicsExtractor.class)
abstract class TooltipRenderMixin {
    // A queued tooltip can be replaced or cancelled before extraction.
    @Inject(method = "extractDeferredElements", at = @At(value = "INVOKE", target = "Ljava/lang/Runnable;run()V"))
    private void mce2e$beginTooltip(CallbackInfo ci) {
        RenderCapture.tooltip(true);
    }

    @Inject(method = "extractDeferredElements", at = @At(value = "INVOKE", target = "Ljava/lang/Runnable;run()V",
            shift = At.Shift.AFTER))
    private void mce2e$endTooltip(CallbackInfo ci) {
        RenderCapture.tooltip(false);
    }
}
