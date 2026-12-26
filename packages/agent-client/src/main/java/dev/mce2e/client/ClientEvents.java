package dev.mce2e.client;

import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.common.NeoForge;

final class ClientEvents {
    private ClientEvents() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ClientChatReceivedEvent e) ->
                ClientEventSink.chat(e.getMessage(), e.isSystem()));
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> ClientEventSink.enter(e.getPlayer().level()));
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> ClientEventSink.leave());
    }
}
