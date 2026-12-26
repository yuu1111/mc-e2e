package dev.mce2e.client;

import dev.mce2e.protocol.GameEvents;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.common.NeoForge;

final class ClientEvents {
    private static Screen previous;
    private static boolean connected;

    private ClientEvents() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ClientChatReceivedEvent e) ->
                GameEvents.emitClient("chat", Map.of("message", e.getMessage().getString(), "system", e.isSystem())));
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> {
            connected = true;
            GameEvents.emitClient("world_enter", Map.of("dimension", e.getPlayer().level().dimension().identifier().toString()));
        });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
            if (connected) GameEvents.emitClient("world_leave", Map.of());
            connected = false;
        });
    }

    static void tick(Minecraft mc) {
        Screen current = mc.gui.screen();
        if (current != previous) {
            GameEvents.emitClient("screen", Map.of("from", name(previous), "to", name(current)));
            previous = current;
        }
    }

    private static String name(Screen screen) {
        return screen == null ? "none" : screen.getClass().getSimpleName();
    }
}
