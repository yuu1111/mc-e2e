package dev.mce2e.server.fabricmixin;

import dev.mce2e.server.ServerEventSink;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
    @Inject(method = "gameEvent", at = @At("HEAD"))
    private void mce2e$place(Holder<GameEvent> event, Vec3 position, GameEvent.Context context, CallbackInfo ci) {
        if (!event.is(GameEvent.BLOCK_PLACE) || context.sourceEntity() == null) return;
        ServerLevel level = (ServerLevel) (Object) this;
        BlockPos pos = BlockPos.containing(position);
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) return;
        ServerEventSink.placed(pos, state);

        BlockPos other;
        if (state.getBlock() instanceof AbstractBedBlock) {
            other = pos.relative(AbstractBedBlock.getConnectedDirection(state));
        } else if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            other = state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER
                    ? pos.above() : pos.below();
        } else {
            return;
        }
        BlockState second = level.getBlockState(other);
        if (second.is(state.getBlock())) {
            ServerEventSink.placed(other, second);
        }
    }
}
