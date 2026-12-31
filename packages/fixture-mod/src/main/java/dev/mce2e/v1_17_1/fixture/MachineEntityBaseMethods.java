package dev.mce2e.v1_17_1.fixture;

class MachineEntityBaseMethods {
    @Override
    public CompoundTag save(CompoundTag output) {
        super.save(output);
        saveState(output);
        output.put("slot", slot().save(new CompoundTag()));
        return output;
    }

    @Override
    public void load(CompoundTag input) {
        super.load(input);
        loadState(input, ItemStack.of(input.getCompound("slot")));
    }
}
