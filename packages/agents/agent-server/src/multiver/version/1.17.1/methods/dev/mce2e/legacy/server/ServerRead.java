package dev.mce2e.legacy.server;

class ServerRead {
    private static CompoundTag saveBlock(BlockEntity block, ServerLevel level) {
        return block.save(new CompoundTag());
    }
}
