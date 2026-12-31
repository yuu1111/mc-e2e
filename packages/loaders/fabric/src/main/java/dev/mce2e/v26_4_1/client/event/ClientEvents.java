package dev.mce2e.v26_4_1.client.event;

import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;

public final class ClientEvents {
    private ClientEvents() {}

    public static void register() {
        ClientReceiveMessageEvents.CHAT.register((message, signed, sender, type, time) ->
                ClientEventSink.chat(message, false));
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> ClientEventSink.chat(message, true));
        ClientPlayConnectionEvents.JOIN.register((listener, sender, client) -> ClientEventSink.enter(listener.getLevel()));
        ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> ClientEventSink.leave());
    }
}
