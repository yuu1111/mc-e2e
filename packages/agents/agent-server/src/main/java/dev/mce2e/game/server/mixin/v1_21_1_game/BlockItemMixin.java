package dev.mce2e.game.server.mixin.v1_21_1_game;

import dev.mce2e.game.server.ServerEventSink;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockItem.class)
abstract class BlockItemMixin {
    @org.spongepowered.asm.mixin.Unique
    private static boolean mce2e$placedBlock(InteractionResult result) {
        return result.consumesAction();
    }

    @Inject(method = "place", at = @At("RETURN"))
    private void mce2e$placed(BlockPlaceContext context, CallbackInfoReturnable<InteractionResult> ci) {
        if (!mce2e$placedBlock(ci.getReturnValue()) || !(context.getLevel() instanceof ServerLevel level)) {
            return;
        }
        BlockPos pos = context.getClickedPos();
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) {
            return;
        }
        ServerEventSink.placed(pos, state);
        if (state.getBlock() instanceof BedBlock && state.getValue(BedBlock.PART) == BedPart.FOOT) {
            BlockPos head = pos.relative(state.getValue(BedBlock.FACING));
            BlockState other = level.getBlockState(head);
            if (other.getBlock() == state.getBlock() && other.getValue(BedBlock.PART) == BedPart.HEAD) {
                ServerEventSink.placed(head, other);
            }
        } else if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER) {
            BlockState upper = level.getBlockState(pos.above());
            if (upper.getBlock() == state.getBlock() && upper.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) {
                ServerEventSink.placed(pos.above(), upper);
            }
        }
    }
}
