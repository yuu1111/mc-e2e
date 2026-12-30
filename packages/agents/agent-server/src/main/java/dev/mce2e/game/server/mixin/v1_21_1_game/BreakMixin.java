package dev.mce2e.game.server.mixin.v1_21_1_game;

import dev.mce2e.game.server.ServerEventSink;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayerGameMode.class)
abstract class BreakMixin {
    @Shadow protected ServerLevel level;
    @Unique private BlockState mce2e$target;

    @Inject(method = "destroyBlock", at = @At("HEAD"))
    private void mce2e$before(BlockPos pos, CallbackInfoReturnable<Boolean> ci) {
        mce2e$target = level.getBlockState(pos);
    }

    @Inject(method = "destroyBlock", at = @At("RETURN"))
    private void mce2e$broken(BlockPos pos, CallbackInfoReturnable<Boolean> ci) {
        if (ci.getReturnValueZ() && !mce2e$target.isAir() && level.getBlockState(pos).getBlock() != mce2e$target.getBlock()) {
            ServerEventSink.broken(pos, mce2e$target);
        }
    }
}
