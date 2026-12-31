package dev.mce2e.v1_20_1.fixture;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

public final class MachineEntity extends MachineEntityBase {
    MachineEntity(BlockPos pos, BlockState state) {
        super(pos, state);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }

    @Override
    protected void saveAdditional(CompoundTag output) {
        super.saveAdditional(output);
        saveState(output);
        output.put("slot", slot().save(new CompoundTag()));
    }

    @Override
    public void load(CompoundTag input) {
        super.load(input);
        loadState(input, ItemStack.of(input.getCompound("slot")));
    }
}
