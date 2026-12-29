package dev.mce2e.legacy.server;

class TickFreeze {
    private static boolean connected(ServerPlayer player) {
        return player.connection.connection.isConnected();
    }
}
