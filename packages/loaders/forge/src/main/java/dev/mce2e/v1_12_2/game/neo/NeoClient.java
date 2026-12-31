package dev.mce2e.v1_12_2.game.neo;

import dev.mce2e.game.client.ClientBridge;

final class NeoClient {
    private NeoClient() {}

    static void setup() {
        ClientBridge.start();
    }
}
