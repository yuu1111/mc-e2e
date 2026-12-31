package dev.mce2e.v26_4_1.client.mixin;

import dev.mce2e.client.ui.RenderCapture;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.block.FluidStateModelSet;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FluidStateModelSet.class)
abstract class FluidModelMixin {
    @Inject(method = "get", at = @At("RETURN"))
    private void mce2e$fluid(FluidState state, CallbackInfoReturnable<FluidModel> ci) {
        RenderCapture.fluid(state, ci.getReturnValue());
    }
}
