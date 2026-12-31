package dev.mce2e.v26_4_1.client.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import dev.mce2e.client.capture.ScreenshotService;
import java.util.function.Supplier;
import net.minecraft.client.gui.render.GuiRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiRenderer.class)
abstract class ShotGuiMixin {
    @Shadow
    private void executeDrawRange(Supplier<String> label, RenderTarget target, GpuBufferSlice transforms,
                                  int start, int end) {
        throw new AssertionError();
    }

    @Inject(method = "draw", at = @At("HEAD"))
    private void mce2e$beginUi(CallbackInfo ci) {
        ScreenshotService.beginUi();
    }

    @Inject(method = "executeDrawRange", at = @At("RETURN"))
    private void mce2e$replayUi(Supplier<String> label, RenderTarget target, GpuBufferSlice transforms,
                                int start, int end, CallbackInfo ci) {
        RenderTarget ui = ScreenshotService.uiTarget();
        if (ui != null && target != ui) {
            try {
                executeDrawRange(label, ui, transforms, start, end);
            } catch (RuntimeException failure) {
                ScreenshotService.uiFailed(failure);
            }
        }
    }
}
