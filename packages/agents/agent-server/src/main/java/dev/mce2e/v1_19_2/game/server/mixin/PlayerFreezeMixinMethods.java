package dev.mce2e.v1_19_2.game.server.mixin;

class PlayerFreezeMixinMethods {
    @Unique
    private static java.net.SocketAddress mce2e$remote(ServerGamePacketListenerImpl listener) {
        return listener.connection.getRemoteAddress();
    }
}
