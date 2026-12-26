package dev.mce2e.client;

import com.mojang.blaze3d.Blaze3D;
import com.mojang.blaze3d.platform.ClipboardManager;
import com.mojang.blaze3d.platform.MessageBox;
import com.mojang.logging.LogUtils;
import java.net.URI;
import net.minecraft.client.Minecraft;
import org.lwjgl.sdl.SDLError;
import org.lwjgl.sdl.SDLHints;
import org.lwjgl.sdl.SDLMouse;
import org.lwjgl.sdl.SDLVideo;
import org.slf4j.Logger;

public final class HeadlessMode {
    static final String ENV = "MCE2E_HEADLESS";
    private static final Logger LOGGER = LogUtils.getLogger();
    private static volatile boolean active;
    private static volatile boolean showSuppressed;
    private static volatile long handle;
    private static volatile String failure;

    private static volatile boolean urlMixinActive;
    private static volatile boolean messageBoxMixinActive;
    private static volatile boolean mouseHandlerMixinActive;
    private static final URI URL_PROBE = URI.create("https://mce2e.invalid/headless-probe");
    private static final String ERROR_PROBE = "mc-e2e headless error probe";
    private static final String CONTINUE_PROBE = "mc-e2e headless continue probe";
    private static Object cancelledProbe;

    private HeadlessMode() {}

    public static boolean requested() {
        String value = System.getenv(ENV);
        if (value == null) {
            value = System.getProperty("mce2e.headless");
        }
        return value != null && (value.equalsIgnoreCase("true") || value.equals("1") || value.equalsIgnoreCase("yes"));
    }

    static void installHints() {
        if (!requested()) {
            return;
        }
        if (!SDLHints.SDL_SetHint(SDLHints.SDL_HINT_WINDOW_ACTIVATE_WHEN_SHOWN, "0")) {
            throw new IllegalStateException("HEADLESS_FAILED: SDL_HINT_WINDOW_ACTIVATE_WHEN_SHOWN could not be set: "
                    + safeError());
        }
        if (!SDLHints.SDL_SetHint(SDLHints.SDL_HINT_WINDOW_ACTIVATE_WHEN_RAISED, "0")) {
            throw new IllegalStateException("HEADLESS_FAILED: SDL_HINT_WINDOW_ACTIVATE_WHEN_RAISED could not be set: "
                    + safeError());
        }
        SDLHints.SDL_SetHint(SDLHints.SDL_HINT_VIDEO_MINIMIZE_ON_FOCUS_LOSS, "0");
    }

    static void activate(Minecraft minecraft) {
        if (!requested()) {
            return;
        }
        if (active) {
            return;
        }
        if (!showSuppressed) {
            fail("Window.show was not suppressed; the headless window mixin is not active");
        }
        if ("1".equals(System.getenv("MCE2E_HEADLESS_FORCE_FAIL"))) {
            fail("simulated headless initialization failure");
        }
        verifyMixinMarkers();
        verifyOsSuppression();
        ClipboardManager clipboard = new ClipboardManager();
        String probe = "mce2e-headless-" + System.nanoTime();
        clipboard.setClipboard(probe);
        if (!clipboard.getClipboard().isEmpty()) {
            fail("Clipboard suppression mixin is not active");
        }
        long windowHandle = minecraft.getWindow().handle();
        if (!SDLVideo.SDL_SetWindowFullscreen(windowHandle, false)) {
            fail("SDL_SetWindowFullscreen(false) failed: " + safeError());
        }
        if (!SDLVideo.SDL_HideWindow(windowHandle)) {
            fail("SDL_HideWindow failed: " + safeError());
        }
        if (!SDLVideo.SDL_SetWindowFocusable(windowHandle, false)) {
            fail("SDL_SetWindowFocusable(false) failed: " + safeError());
        }
        if (!SDLVideo.SDL_SetWindowMouseGrab(windowHandle, false)) {
            fail("SDL_SetWindowMouseGrab(false) failed: " + safeError());
        }
        if (!SDLMouse.SDL_SetWindowRelativeMouseMode(windowHandle, false)) {
            fail("SDL_SetWindowRelativeMouseMode(false) failed: " + safeError());
        }
        long flags = SDLVideo.SDL_GetWindowFlags(windowHandle);
        validateFlags(flags);
        if ((flags & SDLVideo.SDL_WINDOW_MOUSE_FOCUS) != 0) {
            LOGGER.info("mc-e2e headless mouse focus only: flags=0x{}", Long.toHexString(flags));
        }
        handle = windowHandle;
        active = true;
        LOGGER.info("mc-e2e headless mode active: handle={} flags=0x{}", windowHandle, Long.toHexString(flags));
    }

    static void guard(Minecraft minecraft) {
        if (!requested() || !active) {
            return;
        }
        long flags = SDLVideo.SDL_GetWindowFlags(handle);
        if ((flags & SDLVideo.SDL_WINDOW_HIDDEN) == 0L) {
            if (!SDLVideo.SDL_HideWindow(handle)) {
                failAndStop(minecraft, "SDL_HideWindow failed while guarding: " + safeError());
                return;
            }
            flags = SDLVideo.SDL_GetWindowFlags(handle);
        }
        if ((flags & SDLVideo.SDL_WINDOW_MOUSE_GRABBED) != 0L || (flags & SDLVideo.SDL_WINDOW_MOUSE_RELATIVE_MODE) != 0L) {
            SDLVideo.SDL_SetWindowMouseGrab(handle, false);
            SDLMouse.SDL_SetWindowRelativeMouseMode(handle, false);
        }
        try {
            validateFlags(SDLVideo.SDL_GetWindowFlags(handle));
        } catch (IllegalStateException e) {
            failAndStop(minecraft, e.getMessage());
        }
    }

    static void releaseMouse() {
        long windowHandle = handle;
        if (active && windowHandle != 0L) {
            SDLVideo.SDL_SetWindowMouseGrab(windowHandle, false);
            SDLMouse.SDL_SetWindowRelativeMouseMode(windowHandle, false);
        }
    }

    static void validateFlags(long flags) {
        if ((flags & SDLVideo.SDL_WINDOW_HIDDEN) == 0L) {
            throw new IllegalStateException("HEADLESS_FAILED: window is not hidden (flags=0x" + Long.toHexString(flags) + ")");
        }
        // MOUSE_FOCUS alone describes pointer location, not keyboard focus or mouse capture.
        if ((flags & SDLVideo.SDL_WINDOW_NOT_FOCUSABLE) == 0L) {
            throw new IllegalStateException("HEADLESS_FAILED: window is focusable");
        }
        if ((flags & SDLVideo.SDL_WINDOW_INPUT_FOCUS) != 0L) {
            throw new IllegalStateException("HEADLESS_FAILED: window still has focus (flags=0x" + Long.toHexString(flags) + ")");
        }
        if ((flags & (SDLVideo.SDL_WINDOW_MOUSE_GRABBED | SDLVideo.SDL_WINDOW_MOUSE_CAPTURE
                | SDLVideo.SDL_WINDOW_MOUSE_RELATIVE_MODE)) != 0L) {
            throw new IllegalStateException("HEADLESS_FAILED: window still has mouse grab (flags=0x" + Long.toHexString(flags) + ")");
        }
        if ((flags & SDLVideo.SDL_WINDOW_FULLSCREEN) != 0L) {
            throw new IllegalStateException("HEADLESS_FAILED: window is fullscreen (flags=0x" + Long.toHexString(flags) + ")");
        }
    }

    private static void verifyOsSuppression() {
        Blaze3D.openUri(URL_PROBE);
        requireCancellation(URL_PROBE, "Blaze3D.openUri");
        MessageBox.error(ERROR_PROBE);
        requireCancellation(ERROR_PROBE, "MessageBox.error");
        boolean proceed = MessageBox.errorWithContinue(CONTINUE_PROBE);
        requireCancellation(CONTINUE_PROBE, "MessageBox.errorWithContinue");
        if (proceed) {
            fail("MessageBox.errorWithContinue returned true");
        }
        LOGGER.info("mc-e2e headless live probe: Blaze3D.openUri=cancelled MessageBox.error=cancelled "
                + "MessageBox.errorWithContinue=cancelled(false) URL submissions=0 SDL dialogs=0");
    }

    public static void recordCancellation(Object argument) {
        if (argument == URL_PROBE || argument == ERROR_PROBE || argument == CONTINUE_PROBE) {
            cancelledProbe = argument;
        }
    }

    private static void requireCancellation(Object expected, String method) {
        if (cancelledProbe != expected) {
            fail(method + " cancellation was not observed");
        }
        cancelledProbe = null;
    }

    public static void guardOsDispatch(String method) {
        if (requested()) {
            fail(method + " reached OS dispatch despite headless suppression");
        }
    }

    public static void markUrlMixinActive() {
        urlMixinActive = true;
    }

    public static void markMessageBoxMixinActive() {
        messageBoxMixinActive = true;
    }

    public static void markMouseHandlerMixinActive() {
        mouseHandlerMixinActive = true;
    }

    private static void verifyMixinMarkers() {
        try {
            Class.forName("com.mojang.blaze3d.Blaze3D");
            Class.forName("com.mojang.blaze3d.platform.MessageBox");
            Class.forName("com.mojang.blaze3d.platform.ClipboardManager");
            Class.forName("net.minecraft.client.MouseHandler");
        } catch (ClassNotFoundException e) {
            fail("Required Minecraft classes could not be loaded: " + e.getMessage());
        }
        if (!urlMixinActive) {
            fail("URL suppression mixin is not active");
        }
        if (!messageBoxMixinActive) {
            fail("Message box suppression mixin is not active");
        }
        if (!mouseHandlerMixinActive) {
            fail("Mouse capture suppression mixin is not active");
        }
    }

    public static void markShowSuppressed() {
        showSuppressed = true;
    }

    public static boolean showSuppressed() {
        return showSuppressed;
    }

    static boolean active() {
        return active;
    }

    static boolean windowHidden(Minecraft minecraft) {
        if (minecraft == null || minecraft.getWindow() == null) {
            return false;
        }
        return (SDLVideo.SDL_GetWindowFlags(minecraft.getWindow().handle()) & SDLVideo.SDL_WINDOW_HIDDEN) != 0L;
    }

    static boolean windowFocused(Minecraft minecraft) {
        if (minecraft == null || minecraft.getWindow() == null) {
            return false;
        }
        long flags = SDLVideo.SDL_GetWindowFlags(minecraft.getWindow().handle());
        return (flags & SDLVideo.SDL_WINDOW_INPUT_FOCUS) != 0L;
    }

    static boolean windowMouseGrabbed(Minecraft minecraft) {
        if (minecraft == null || minecraft.getWindow() == null) {
            return false;
        }
        return (SDLVideo.SDL_GetWindowFlags(minecraft.getWindow().handle()) & SDLVideo.SDL_WINDOW_MOUSE_GRABBED) != 0L;
    }

    static boolean windowMouseRelativeMode(Minecraft minecraft) {
        if (minecraft == null || minecraft.getWindow() == null) {
            return false;
        }
        return (SDLVideo.SDL_GetWindowFlags(minecraft.getWindow().handle()) & SDLVideo.SDL_WINDOW_MOUSE_RELATIVE_MODE) != 0L;
    }

    static String failure() {
        return failure;
    }

    private static void failAndStop(Minecraft minecraft, String message) {
        failure = message;
        LOGGER.error("mc-e2e {}", message);
        minecraft.execute(minecraft::stop);
    }

    private static void fail(String message) {
        failure = message;
        throw new IllegalStateException("HEADLESS_FAILED: " + message);
    }

    private static String safeError() {
        String error = SDLError.SDL_GetError();
        return error == null ? "<no SDL error>" : error;
    }
}
