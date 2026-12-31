package dev.mce2e.v1_11_2.game.server;

import com.google.common.net.InetAddresses;

class TickFreezeMethods {
    public static boolean trustsServer(SocketAddress address) {
        return address instanceof InetSocketAddress socket && !socket.isUnresolved()
                && (TRUSTED_SERVER == null ? socket.getAddress().isLoopbackAddress()
                        : TRUSTED_SERVER.equals(InetAddresses.toUriString(socket.getAddress()) + ":" + socket.getPort()));
    }
}
