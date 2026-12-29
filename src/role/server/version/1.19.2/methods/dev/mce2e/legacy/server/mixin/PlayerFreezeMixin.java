package dev.mce2e.legacy.server.mixin;

class PlayerFreezeMixin {
    @Unique
    private static java.net.SocketAddress mce2e$remote(ServerGamePacketListenerImpl listener) {
        return listener.connection.getRemoteAddress();
    }
}
