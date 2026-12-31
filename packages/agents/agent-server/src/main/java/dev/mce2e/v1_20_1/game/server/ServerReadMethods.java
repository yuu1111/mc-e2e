package dev.mce2e.v1_20_1.game.server;

class ServerReadMethods {
    private static CompoundTag saveBlock(BlockEntity block, ServerLevel level) {
        return block.saveWithFullMetadata();
    }
}
