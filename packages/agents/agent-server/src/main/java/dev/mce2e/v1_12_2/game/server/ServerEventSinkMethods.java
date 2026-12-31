package dev.mce2e.v1_12_2.game.server;

class ServerEventSinkMethods {
    private static String blockName(BlockState state) {
        return state.getBlock().getRegistryName().toString();
    }
}
