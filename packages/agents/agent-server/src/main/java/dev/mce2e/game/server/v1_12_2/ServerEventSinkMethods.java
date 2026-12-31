package dev.mce2e.game.server.v1_12_2;

class ServerEventSinkMethods {
    private static String blockName(BlockState state) {
        return state.getBlock().getRegistryName().toString();
    }
}
