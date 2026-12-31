package dev.mce2e.v26_4_1.neoforge.client.input;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.neoforged.neoforge.client.ClientHooks;

final class ScreenInput {
    private ScreenInput() {}

    static boolean mouseClicked(Screen screen, MouseButtonEvent event) {
        if (ClientHooks.onScreenMouseClickedPre(screen, event, false)) {
            return true;
        }
        boolean handled = screen.mouseClicked(event, false);
        return ClientHooks.onScreenMouseClickedPost(screen, event, false, handled);
    }

    static boolean mouseReleased(Screen screen, MouseButtonEvent event) {
        if (ClientHooks.onScreenMouseReleasedPre(screen, event)) {
            return true;
        }
        boolean handled = screen.mouseReleased(event);
        return ClientHooks.onScreenMouseReleasedPost(screen, event, handled);
    }

    static void mouseDragged(Screen screen, MouseButtonEvent event, double dx, double dy) {
        screen.mouseDragged(event, dx, dy);
    }

    static boolean keyPressed(Screen screen, KeyEvent event) {
        return ClientHooks.onScreenKeyPressedPre(screen, event) || screen.keyPressed(event)
                || ClientHooks.onScreenKeyPressedPost(screen, event);
    }

    static boolean keyReleased(Screen screen, KeyEvent event) {
        return ClientHooks.onScreenKeyReleasedPre(screen, event) || screen.keyReleased(event)
                || ClientHooks.onScreenKeyReleasedPost(screen, event);
    }
}
