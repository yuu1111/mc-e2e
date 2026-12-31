package dev.mce2e.v1_17_1.game.server;

class ServerReadMethods {
    private static CompoundTag saveBlock(BlockEntity block, ServerLevel level) {
        return block.save(new CompoundTag());
    }
}
