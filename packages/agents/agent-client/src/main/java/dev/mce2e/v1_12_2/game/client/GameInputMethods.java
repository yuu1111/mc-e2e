package dev.mce2e.v1_12_2.game.client;

import dev.mce2e.game.client.mixin.ScreenInputAccess;
import dev.mce2e.game.window.HiddenWindow;
import org.lwjgl.input.Mouse;
import org.lwjgl.input.Keyboard;

class GameInputMethods {
    static void moveCursor(Minecraft mc, Screen screen, double x, double y) {
        int px = Math.min(mc.displayWidth - 1, (int) Math.ceil(x * mc.displayWidth / screen.width));
        int py = (int) Math.ceil((screen.height - 1 - Math.floor(y)) * mc.displayHeight / screen.height);
        if (HiddenWindow.requested()) {
            LwjglInput.move(px, py);
        } else {
            Mouse.setCursorPosition(px, py);
        }
    }

    private static boolean typeChar(Screen screen, char character) {
        return LwjglInput.type(screen, character, Keyboard.KEY_NONE);
    }

    private static void dragTo(Screen screen, MouseButtonEvent current, MouseButtonEvent previous, int elapsed) {
        ((ScreenInputAccess) screen).mce2e$mouseClickMove((int) current.x(), (int) current.y(), current.button(), elapsed * 50L);
    }

    private static int button(String name) {
        return switch (name) {
            case "left" -> 0;
            case "right" -> 1;
            case "middle" -> 2;
            default -> throw invalid("Expected left, middle or right");
        };
    }

    static boolean mouseClicked(Screen screen, MouseButtonEvent event) {
        return LwjglInput.click(screen, (int) event.x(), (int) event.y(), event.button());
    }

    static boolean mouseReleased(Screen screen, MouseButtonEvent event) {
        ((ScreenInputAccess) screen).mce2e$mouseReleased((int) event.x(), (int) event.y(), event.button());
        return true;
    }

    private static Input mouseBinding(int button) {
        return binding(button - 100);
    }

    private static Input binding(int code) {
        return new Input(() -> {
            if (code == Keyboard.KEY_ESCAPE) {
                Minecraft.getInstance().displayInGameMenu();
            }
            KeyMapping.setKeyBindState(code, true);
            KeyMapping.onTick(code);
            return true;
        }, () -> {
            KeyMapping.setKeyBindState(code, false);
            return true;
        });
    }

    private static Input keyboard(Minecraft mc, Screen screen, JsonObject body, int modifiers, JsonObject result) {
        String name = string(body, "key", null);
        int code = LwjglInput.code(name);
        result.addProperty("key", name);
        if (screen == null) {
            return binding(code);
        }
        char character = name.length() == 1 ? name.charAt(0) : code == Keyboard.KEY_SPACE ? ' ' : 0;
        return new Input(() -> LwjglInput.modified(modifiers, () -> LwjglInput.type(screen, character, code)),
                () -> {
                    KeyMapping.setKeyBindState(code, false);
                    return true;
                });
    }
}
