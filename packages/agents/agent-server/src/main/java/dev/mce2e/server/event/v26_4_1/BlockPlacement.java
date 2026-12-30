package dev.mce2e.server.event.v26_4_1;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

public final class BlockPlacement {
    private static final ScopedValue<BlockPlacement> ACTIVE = ScopedValue.newInstance();

    private final ServerLevel level;
    private final BlockPos clicked;
    private final BlockItem item;
    private final Map<BlockPos, BlockState> before = new LinkedHashMap<>();

    private BlockPlacement(ServerLevel level, BlockPos clicked, BlockItem item) {
        this.level = level;
        this.clicked = clicked.immutable();
        this.item = item;
    }

    public static InteractionResult use(UseOnContext context, Supplier<InteractionResult> action) {
        if (!(context.getLevel() instanceof ServerLevel level)
                || !(context.getItemInHand().getItem() instanceof BlockItem item) || ACTIVE.isBound()) {
            return action.get();
        }
        BlockPlacement placement = new BlockPlacement(level, context.getClickedPos(), item);
        InteractionResult result = ScopedValue.where(ACTIVE, placement).call(action::get);
        if (result.consumesAction()) {
            placement.before.forEach(placement::confirm);
        }
        return result;
    }

    public static void beforeWrite(Level level, BlockPos pos) {
        if (!ACTIVE.isBound()) {
            return;
        }
        BlockPlacement placement = ACTIVE.get();
        if (placement.level == level) {
            placement.before.computeIfAbsent(pos.immutable(), level::getBlockState);
        }
    }

    private void confirm(BlockPos pos, BlockState original) {
        if (!level.hasChunkAt(pos)) {
            return;
        }
        BlockState current = level.getBlockState(pos);
        if (current == original || current.isAir()) {
            return;
        }
        if (original.isAir() || original.canBeReplaced()
                || (clicked.equals(pos) && original.is(item.getBlock()) && current.is(item.getBlock()))) {
            ServerEventSink.placed(pos, current);
        }
    }
}
