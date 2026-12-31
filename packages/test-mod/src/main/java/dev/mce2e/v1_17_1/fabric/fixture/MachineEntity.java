package dev.mce2e.v1_17_1.fabric.fixture;

import net.fabricmc.fabric.api.block.entity.BlockEntityClientSerializable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

public final class MachineEntity extends MachineEntityBase implements BlockEntityClientSerializable {
    MachineEntity(BlockPos pos, BlockState state) {
        super(pos, state);
    }

    @Override
    public CompoundTag toClientTag(CompoundTag output) {
        return save(output);
    }

    @Override
    public void fromClientTag(CompoundTag input) {
        load(input);
    }
}
