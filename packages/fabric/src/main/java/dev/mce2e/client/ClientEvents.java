package dev.mce2e.client;

import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;

final class ClientEvents {
    private ClientEvents() {}

    static void register() {
        ClientReceiveMessageEvents.CHAT.register((message, signed, sender, type, time) ->
                ClientEventSink.chat(message, false));
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> ClientEventSink.chat(message, true));
        ClientPlayConnectionEvents.JOIN.register((listener, sender, client) -> ClientEventSink.enter(listener.getLevel()));
        ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> ClientEventSink.leave());
    }
}
