package dev.mce2e.game.server.mixin.v1_13_2;

import dev.mce2e.game.server.ServerEventSink;
import net.minecraft.block.state.IBlockState;
import net.minecraft.server.management.PlayerInteractionManager;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

@Mixin(PlayerInteractionManager.class)
abstract class BreakMixin {
    @Inject(method = "removeBlock(Lnet/minecraft/util/math/BlockPos;Z)Z", at = @At("RETURN"),
            locals = LocalCapture.CAPTURE_FAILHARD, remap = false)
    private void mce2e$removed(BlockPos pos, boolean harvest, CallbackInfoReturnable<Boolean> ci, IBlockState original) {
        if (ci.getReturnValueZ() && !mce2e$isAir(original)) {
            ServerEventSink.broken(pos, original);
        }
    }

    @org.spongepowered.asm.mixin.Unique
    private static boolean mce2e$isAir(IBlockState state) {
        return state.isAir();
    }
}
