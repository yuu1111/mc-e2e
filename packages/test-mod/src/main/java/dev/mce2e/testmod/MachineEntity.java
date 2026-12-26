package dev.mce2e.testmod;

import dev.mce2e.protocol.GameEvents;
import dev.mce2e.protocol.Inspectable;
import java.util.Map;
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
    private int energy;
    private int phase;
    private int setting;
    private int page;
    private boolean running;
    private String note = "";
    private ItemStack slot = ItemStack.EMPTY;

    MachineEntity(BlockPos pos, BlockState state) {
        super(TestMod.MACHINE_TYPE.get(), pos, state);
    }

    public int energy() { return energy; }
    public int phase() { return phase; }
    public int level() { return setting; }
    public int page() { return page; }
    public int count() { return slot.getCount(); }

    @Override
    public Map<String, ?> inspectState() {
        return Map.of("energy", energy, "phase", phase, "level", setting, "page", page, "count", count());
    }

    void apply(ServerPlayer player, String op, int value) {
        switch (op) {
            case "slider" -> {
                if (value < 0 || value > 10) return;
                setting = value;
            }
            case "scroll" -> {
                if (value < 0 || value > 3) return;
                page = value;
            }
            case "slot" -> {
                if (value != 1 || !slot.isEmpty()) return;
                Inventory inventory = player.getInventory();
                for (int i = 0; i < inventory.getNonEquipmentItems().size(); i++) {
                    if (inventory.getItem(i).getItem() == Items.DIAMOND) {
                        slot = inventory.removeItem(i, 1);
                        break;
                    }
                }
                if (slot.isEmpty()) return;
                player.inventoryMenu.broadcastChanges();
            }
            case "drag" -> {
                if (value != 1 || slot.isEmpty()) return;
                Inventory inventory = player.getInventory();
                if (inventory.getFreeSlot() < 0 && inventory.getSlotWithRemainingSpace(slot) < 0) return;
                if (!inventory.add(slot)) return;
                slot = ItemStack.EMPTY;
                player.inventoryMenu.broadcastChanges();
            }
            case "power" -> {
                if (value != 1 || running || phase >= 10) return;
                running = true;
            }
            default -> { return; }
        }
        sync();
        GameEvents.emit("mce2e_test:changed", Map.of("op", op, "value", value, "count", count(),
                "level", setting, "page", page, "energy", energy, "phase", phase));
    }

    void tick() {
        if (!running) return;
        energy += setting;
        if (++phase >= 10) running = false;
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
        output.putInt("energy", energy);
        output.putInt("phase", phase);
        output.putInt("level", setting);
        output.putInt("page", page);
        output.putBoolean("running", running);
        output.putString("test:作業メモ.01", note);
        output.store("slot", ItemStack.OPTIONAL_CODEC, slot);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        energy = input.getIntOr("energy", 0);
        phase = input.getIntOr("phase", 0);
        setting = input.getIntOr("level", 0);
        page = input.getIntOr("page", 0);
        running = input.getBooleanOr("running", false);
        note = input.getStringOr("test:作業メモ.01", "");
        slot = input.read("slot", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY);
    }
}
