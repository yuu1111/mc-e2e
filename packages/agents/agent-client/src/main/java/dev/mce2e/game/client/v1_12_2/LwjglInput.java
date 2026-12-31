package dev.mce2e.game.client.v1_12_2;

import dev.mce2e.game.client.mixin.ScreenInputAccess;
import net.minecraft.client.gui.GuiScreen;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.http.BridgeException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

public final class LwjglInput {
    private static int modifiers;
    private static int cursorX = -1;
    private static int cursorY = -1;

    private LwjglInput() {}

    static void move(int x, int y) {
        cursorX = x;
        cursorY = y;
    }

    public static int mouseX() {
        return cursorX < 0 ? Mouse.getX() : cursorX;
    }

    public static int mouseY() {
        return cursorY < 0 ? Mouse.getY() : cursorY;
    }

    static int modifier(String name) {
        return switch (name.toLowerCase(Locale.ROOT)) {
            case "shift" -> 1;
            case "ctrl", "control" -> 2;
            case "alt" -> 4;
            case "super", "meta" -> 8;
            default -> throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Unknown modifier: " + name);
        };
    }

    public static boolean isDown(int key) {
        return switch (key) {
            case Keyboard.KEY_LSHIFT, Keyboard.KEY_RSHIFT -> (modifiers & 1) != 0;
            case Keyboard.KEY_LCONTROL, Keyboard.KEY_RCONTROL -> (modifiers & 2) != 0;
            case Keyboard.KEY_LMENU, Keyboard.KEY_RMENU -> (modifiers & 4) != 0;
            case Keyboard.KEY_LMETA, Keyboard.KEY_RMETA -> (modifiers & 8) != 0;
            default -> false;
        };
    }

    static boolean modified(int mask, BooleanSupplier event) {
        int previous = modifiers;
        modifiers = mask;
        try {
            return event.getAsBoolean();
        } finally {
            modifiers = previous;
        }
    }

    static int code(String key) {
        String name = key.toUpperCase(Locale.ROOT);
        String symbol = switch (name) {
            case "ENTER" -> "RETURN";
            case "CTRL", "CONTROL", "LEFT.CONTROL" -> "LCONTROL";
            case "RIGHT.CONTROL" -> "RCONTROL";
            case "SHIFT", "LEFT.SHIFT" -> "LSHIFT";
            case "RIGHT.SHIFT" -> "RSHIFT";
            case "ALT", "LEFT.ALT" -> "LMENU";
            case "RIGHT.ALT" -> "RMENU";
            case "LEFT.SUPER" -> "LMETA";
            case "RIGHT.SUPER" -> "RMETA";
            case "PAGEUP", "PAGE_UP", "PAGE.UP" -> "PRIOR";
            case "PAGEDOWN", "PAGE_DOWN", "PAGE.DOWN" -> "NEXT";
            case "BACKSPACE" -> "BACK";
            case "LEFT.BRACKET" -> "LBRACKET";
            case "RIGHT.BRACKET" -> "RBRACKET";
            case "GRAVE.ACCENT" -> "GRAVE";
            case "EQUAL" -> "EQUALS";
            case "CAPS.LOCK" -> "CAPITAL";
            case "SCROLL.LOCK" -> "SCROLL";
            case "NUM.LOCK" -> "NUMLOCK";
            case "PRINT.SCREEN" -> "SYSRQ";
            default -> name.replace("KEYPAD.", "NUMPAD");
        };
        int code = Keyboard.getKeyIndex(symbol);
        if (code == Keyboard.KEY_NONE) {
            throw BridgeException.badRequest(Protocol.UNKNOWN_KEY, "Unsupported key: " + key);
        }
        return code;
    }

    static boolean type(GuiScreen screen, char c, int code) {
        try {
            ((ScreenInputAccess) screen).mce2e$keyTyped(c, code);
            return true;
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    static boolean click(GuiScreen screen, int x, int y, int button) {
        try {
            ((ScreenInputAccess) screen).mce2e$mouseClicked(x, y, button);
            return true;
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }
}
