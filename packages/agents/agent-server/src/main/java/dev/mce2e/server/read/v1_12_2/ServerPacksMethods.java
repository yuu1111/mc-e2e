package dev.mce2e.server.read.v1_12_2;

import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.http.BridgeException;

class ServerPacksMethods {
    public static Map<String, List<String>> loaded(MinecraftServer server) {
        throw BridgeException.unprocessable(Protocol.INVALID_REQUEST, "Minecraft 1.12.2 does not support server data packs");
    }
}
