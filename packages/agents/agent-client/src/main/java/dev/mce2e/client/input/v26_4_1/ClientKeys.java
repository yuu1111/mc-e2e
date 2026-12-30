package dev.mce2e.client.input.v26_4_1;

import com.mojang.blaze3d.platform.InputConstants;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.http.BridgeException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.lwjgl.sdl.SDLKeyboard;
import org.lwjgl.sdl.SDLKeycode;

final class ClientKeys {
    private ClientKeys() {}

    record KeyInput(int scancode, int keycode) {}

    private static final Map<String, KeyInput> KEYS = createKeys();

    private static Map<String, KeyInput> createKeys() {
        Map<String, KeyInput> keys = new HashMap<>();
        keys.put("escape", new KeyInput(InputConstants.KEY_ESCAPE, SDLKeycode.SDLK_ESCAPE));
        keys.put("tab", new KeyInput(InputConstants.KEY_TAB, SDLKeycode.SDLK_TAB));
        keys.put("enter", new KeyInput(InputConstants.KEY_RETURN, SDLKeycode.SDLK_RETURN));
        keys.put("return", new KeyInput(InputConstants.KEY_RETURN, SDLKeycode.SDLK_RETURN));
        keys.put("space", new KeyInput(InputConstants.KEY_SPACE, SDLKeycode.SDLK_SPACE));
        keys.put("backspace", new KeyInput(InputConstants.KEY_BACKSPACE, SDLKeycode.SDLK_BACKSPACE));
        keys.put("delete", new KeyInput(InputConstants.KEY_DELETE, SDLKeycode.SDLK_DELETE));
        keys.put("up", new KeyInput(InputConstants.KEY_UP, SDLKeycode.SDLK_UP));
        keys.put("down", new KeyInput(InputConstants.KEY_DOWN, SDLKeycode.SDLK_DOWN));
        keys.put("left", new KeyInput(InputConstants.KEY_LEFT, SDLKeycode.SDLK_LEFT));
        keys.put("right", new KeyInput(InputConstants.KEY_RIGHT, SDLKeycode.SDLK_RIGHT));
        keys.put("home", new KeyInput(InputConstants.KEY_HOME, SDLKeycode.SDLK_HOME));
        keys.put("end", new KeyInput(InputConstants.KEY_END, SDLKeycode.SDLK_END));
        keys.put("page_up", new KeyInput(InputConstants.KEY_PAGEUP, SDLKeycode.SDLK_PAGEUP));
        keys.put("pageup", new KeyInput(InputConstants.KEY_PAGEUP, SDLKeycode.SDLK_PAGEUP));
        keys.put("page_down", new KeyInput(InputConstants.KEY_PAGEDOWN, SDLKeycode.SDLK_PAGEDOWN));
        keys.put("pagedown", new KeyInput(InputConstants.KEY_PAGEDOWN, SDLKeycode.SDLK_PAGEDOWN));
        keys.put("insert", new KeyInput(InputConstants.KEY_INSERT, SDLKeycode.SDLK_INSERT));
        for (int i = 0; i < 26; i++) {
            char character = (char) ('a' + i);
            keys.put(String.valueOf(character), new KeyInput(InputConstants.KEY_A + i, character));
        }
        int[] digitScancodes = {
                InputConstants.KEY_0, InputConstants.KEY_1, InputConstants.KEY_2, InputConstants.KEY_3, InputConstants.KEY_4,
                InputConstants.KEY_5, InputConstants.KEY_6, InputConstants.KEY_7, InputConstants.KEY_8, InputConstants.KEY_9
        };
        for (int i = 0; i < digitScancodes.length; i++) {
            keys.put(String.valueOf((char) ('0' + i)), new KeyInput(digitScancodes[i], '0' + i));
        }
        return Map.copyOf(keys);
    }

    static KeyInput resolve(String name) {
        KeyInput key = KEYS.get(name.toLowerCase(Locale.ROOT));
        if (key != null) {
            return key;
        }
        if (!name.isBlank() && name.indexOf(0) < 0) {
            int scan = SDLKeyboard.SDL_GetScancodeFromName(name);
            if (scan != 0) {
                int code = SDLKeyboard.SDL_GetKeyFromScancode(scan, (short) 0, false);
                if (code != 0) {
                    return new KeyInput(scan, code);
                }
            }
        }
        throw BridgeException.badRequest(Protocol.UNKNOWN_KEY, "Unsupported key: " + name);
    }
}
