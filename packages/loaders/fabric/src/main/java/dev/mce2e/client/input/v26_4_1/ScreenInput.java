package dev.mce2e.client.input.v26_4_1;

import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

final class ScreenInput {
    private ScreenInput() {}

    static boolean mouseClicked(Screen screen, MouseButtonEvent event) {
        if (!ScreenMouseEvents.allowMouseClick(screen).invoker().allowMouseClick(screen, event)) {
            return true;
        }
        ScreenMouseEvents.beforeMouseClick(screen).invoker().beforeMouseClick(screen, event);
        boolean handled = screen.mouseClicked(event, false);
        return handled | ScreenMouseEvents.afterMouseClick(screen).invoker().afterMouseClick(screen, event, handled);
    }

    static boolean mouseReleased(Screen screen, MouseButtonEvent event) {
        if (!ScreenMouseEvents.allowMouseRelease(screen).invoker().allowMouseRelease(screen, event)) {
            return true;
        }
        ScreenMouseEvents.beforeMouseRelease(screen).invoker().beforeMouseRelease(screen, event);
        boolean handled = screen.mouseReleased(event);
        return handled | ScreenMouseEvents.afterMouseRelease(screen).invoker().afterMouseRelease(screen, event, handled);
    }

    static void mouseDragged(Screen screen, MouseButtonEvent event, double dx, double dy) {
        if (!ScreenMouseEvents.allowMouseDrag(screen).invoker().allowMouseDrag(screen, event, dx, dy)) {
            return;
        }
        ScreenMouseEvents.beforeMouseDrag(screen).invoker().beforeMouseDrag(screen, event, dx, dy);
        boolean handled = screen.mouseDragged(event, dx, dy);
        ScreenMouseEvents.afterMouseDrag(screen).invoker().afterMouseDrag(screen, event, dx, dy, handled);
    }

    static boolean keyPressed(Screen screen, KeyEvent event) {
        if (!ScreenKeyboardEvents.allowKeyPress(screen).invoker().allowKeyPress(screen, event)) {
            return true;
        }
        ScreenKeyboardEvents.beforeKeyPress(screen).invoker().beforeKeyPress(screen, event);
        boolean handled = screen.keyPressed(event);
        ScreenKeyboardEvents.afterKeyPress(screen).invoker().afterKeyPress(screen, event);
        return handled;
    }

    static boolean keyReleased(Screen screen, KeyEvent event) {
        if (!ScreenKeyboardEvents.allowKeyRelease(screen).invoker().allowKeyRelease(screen, event)) {
            return true;
        }
        ScreenKeyboardEvents.beforeKeyRelease(screen).invoker().beforeKeyRelease(screen, event);
        boolean handled = screen.keyReleased(event);
        ScreenKeyboardEvents.afterKeyRelease(screen).invoker().afterKeyRelease(screen, event);
        return handled;
    }
}
