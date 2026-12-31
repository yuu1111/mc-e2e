package dev.mce2e.v1_19_2.game.server;

class TickFreezeMethods {
    private static boolean connected(ServerPlayer player) {
        return player.connection.connection.isConnected();
    }
}
