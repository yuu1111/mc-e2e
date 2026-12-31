package dev.mce2e.game.neo.v1_12_2;

import dev.mce2e.game.client.ClientBridge;

final class NeoClient {
    private NeoClient() {}

    static void setup() {
        ClientBridge.start();
    }
}
