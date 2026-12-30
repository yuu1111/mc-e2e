package dev.mce2e.game.server.v1_20_1;

class ServerReadMethods {
    private static CompoundTag saveBlock(BlockEntity block, ServerLevel level) {
        return block.saveWithFullMetadata();
    }
}
