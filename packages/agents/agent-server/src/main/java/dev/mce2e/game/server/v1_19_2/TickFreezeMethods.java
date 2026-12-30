package dev.mce2e.game.server.v1_19_2;

class TickFreezeMethods {
    private static boolean connected(ServerPlayer player) {
        return player.connection.connection.isConnected();
    }
}
