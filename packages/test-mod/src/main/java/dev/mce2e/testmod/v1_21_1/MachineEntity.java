package dev.mce2e.testmod.v1_21_1;

import dev.mce2e.testmod.machine.MachineState;
import dev.mce2e.protocol.GameEvents;
import dev.mce2e.protocol.Inspectable;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class MachineEntity extends BlockEntity implements Inspectable {
    private MachineState machine = MachineState.IDLE;
    private String note = "";
    private ItemStack slot = ItemStack.EMPTY;

    MachineEntity(BlockPos pos, BlockState state) {
        super(TestMod.machineType(), pos, state);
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

    void apply(Player player, String op, int value) {
        switch (op) {
            case "slot" -> {
                if (value != 1 || !slot.isEmpty()) { return; }
                Inventory inventory = player.getInventory();
                for (int i = 0; i < inventory.items.size(); i++) {
                    if (inventory.getItem(i).getItem() == Items.DIAMOND) {
                        slot = inventory.removeItem(i, 1);
                        break;
                    }
                }
                if (slot.isEmpty()) { return; }
                player.inventoryMenu.broadcastChanges();
            }
            case "drag" -> {
                if (value != 1 || slot.isEmpty()) { return; }
                Inventory inventory = player.getInventory();
                if (inventory.getFreeSlot() < 0 && inventory.getSlotWithRemainingSpace(slot) < 0) { return; }
                if (!inventory.add(slot)) { return; }
                slot = ItemStack.EMPTY;
                player.inventoryMenu.broadcastChanges();
            }
            default -> {
                java.util.Optional<MachineState> next = machine.control(op, value);
                if (next.isEmpty()) { return; }
                machine = next.get();
            }
        }
        sync();
        GameEvents.emit("mce2e_test:changed", Map.of("op", op, "value", value, "count", count(),
                "level", level(), "page", page(), "energy", energy(), "phase", phase()));
    }

    void tick() {
        if (!machine.running()) { return; }
        machine = machine.tick();
        sync();
    }

    private void sync() {
        setChanged();
        BlockState state = getBlockState();
        level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
    }

    void dropInventory() {
        Block.popResource(level, worldPosition, slot.copyAndClear());
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    protected void saveAdditional(CompoundTag output, HolderLookup.Provider registries) {
        super.saveAdditional(output, registries);
        output.putInt("energy", energy());
        output.putInt("phase", phase());
        output.putInt("level", level());
        output.putInt("page", page());
        output.putBoolean("running", machine.running());
        output.putString("test:作業メモ.01", note);
        output.put("slot", slot.saveOptional(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag input, HolderLookup.Provider registries) {
        super.loadAdditional(input, registries);
        machine = new MachineState(input.getInt("energy"), input.getInt("phase"),
                input.getInt("level"), input.getInt("page"), input.getBoolean("running"));
        note = input.getString("test:作業メモ.01");
        slot = ItemStack.parseOptional(registries, input.getCompound("slot"));
    }
}
