package dev.mce2e.client.event.v26_4_1;

import dev.mce2e.protocol.GameEvents;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;

public final class ClientEventSink {
    private static Screen previous;
    private static boolean connected;

    private ClientEventSink() {}

    static void chat(Component message, boolean system) {
        GameEvents.emitClient("chat", Map.of("message", message.getString(), "system", system));
    }

    static void enter(Level level) {
        connected = true;
        GameEvents.emitClient("world_enter", Map.of("dimension", level.dimension().identifier().toString()));
    }

    static void leave() {
        if (connected) {
            GameEvents.emitClient("world_leave", Map.of());
        }
        connected = false;
    }

    public static void tick(Minecraft mc) {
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
