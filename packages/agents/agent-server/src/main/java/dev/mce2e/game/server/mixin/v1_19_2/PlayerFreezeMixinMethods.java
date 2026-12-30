package dev.mce2e.game.server.mixin.v1_19_2;

class PlayerFreezeMixinMethods {
    @Unique
    private static java.net.SocketAddress mce2e$remote(ServerGamePacketListenerImpl listener) {
        return listener.connection.getRemoteAddress();
    }
}
