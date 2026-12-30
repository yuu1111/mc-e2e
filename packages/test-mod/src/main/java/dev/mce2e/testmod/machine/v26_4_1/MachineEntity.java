package dev.mce2e.testmod.machine.v26_4_1;

import dev.mce2e.protocol.GameEvents;
import dev.mce2e.protocol.Inspectable;
import dev.mce2e.testmod.registry.TestModIds;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public final class MachineEntity extends BlockEntity implements Inspectable {
    private MachineState machine = MachineState.IDLE;
    private String note = "";
    private ItemStack slot = ItemStack.EMPTY;

    MachineEntity(BlockPos pos, BlockState state) {
        super(MachineRegistration.type(), pos, state);
    }

    public int energy() { return machine.energy(); }
    public int phase() { return machine.phase(); }
    public int level() { return machine.level(); }
    public int page() { return machine.page(); }
    public int count() { return slot.getCount(); }

    @Override
    public Map<String, ?> inspectState() {
        return Map.of("energy", energy(), "phase", phase(), "level", level(), "page", page(), "count", count());
    }

    void apply(ServerPlayer player, String op, int value) {
        switch (op) {
            case "slot" -> {
                if (value != 1 || !slot.isEmpty()) {
                    return;
                }
                Inventory inventory = player.getInventory();
                for (int i = 0; i < inventory.getNonEquipmentItems().size(); i++) {
                    if (inventory.getItem(i).getItem() == Items.DIAMOND) {
                        slot = inventory.removeItem(i, 1);
                        break;
                    }
                }
                if (slot.isEmpty()) {
                    return;
                }
                player.inventoryMenu.broadcastChanges();
            }
            case "drag" -> {
                if (value != 1 || slot.isEmpty()) {
                    return;
                }
                Inventory inventory = player.getInventory();
                if (inventory.getFreeSlot() < 0 && inventory.getSlotWithRemainingSpace(slot) < 0) {
                    return;
                }
                if (!inventory.add(slot)) {
                    return;
                }
                slot = ItemStack.EMPTY;
                player.inventoryMenu.broadcastChanges();
            }
            default -> {
                Optional<MachineState> next = machine.control(op, value);
                if (next.isEmpty()) {
                    return;
                }
                machine = next.get();
            }
        }
        sync();
        GameEvents.emit(TestModIds.ID + ":changed", Map.of("op", op, "value", value, "count", count(),
                "level", level(), "page", page(), "energy", energy(), "phase", phase()));
    }

    void tick() {
        if (!machine.running()) {
            return;
        }
        machine = machine.tick();
        sync();
    }

    private void sync() {
        setChanged();
        BlockState state = getBlockState();
        level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        Block.popResource(level, pos, slot.copyAndClear());
        super.preRemoveSideEffects(pos, state);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderGetter.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putInt("energy", energy());
        output.putInt("phase", phase());
        output.putInt("level", level());
        output.putInt("page", page());
        output.putBoolean("running", machine.running());
        output.putString("test:作業メモ.01", note);
        output.store("slot", ItemStack.OPTIONAL_CODEC, slot);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        machine = new MachineState(input.getIntOr("energy", 0), input.getIntOr("phase", 0),
                input.getIntOr("level", 0), input.getIntOr("page", 0), input.getBooleanOr("running", false));
        note = input.getStringOr("test:作業メモ.01", "");
        slot = input.read("slot", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY);
    }
}
