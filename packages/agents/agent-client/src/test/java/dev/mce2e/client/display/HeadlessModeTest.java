package dev.mce2e.client.display;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.lwjgl.sdl.SDLVideo;

class HeadlessModeTest {
    @Test
    void hoverAloneIsNotInputFocusOrCapture() {
        long observed = 0x90002428L;
        assertDoesNotThrow(() -> HeadlessMode.validateFlags(observed));
        for (long unsafe : new long[]{observed & ~SDLVideo.SDL_WINDOW_HIDDEN,
                observed & ~SDLVideo.SDL_WINDOW_NOT_FOCUSABLE, observed | SDLVideo.SDL_WINDOW_INPUT_FOCUS,
                observed | SDLVideo.SDL_WINDOW_MOUSE_CAPTURE, observed | SDLVideo.SDL_WINDOW_MOUSE_GRABBED,
                observed | SDLVideo.SDL_WINDOW_MOUSE_RELATIVE_MODE, observed | SDLVideo.SDL_WINDOW_FULLSCREEN}) {
            assertThrows(IllegalStateException.class, () -> HeadlessMode.validateFlags(unsafe));
        }
    }
}
