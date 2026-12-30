package dev.mce2e.client.input.v26_4_1;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.http.BridgeException;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;
import net.minecraft.client.InputType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import org.lwjgl.sdl.SDLKeycode;

public final class GameInput {
    static final int MAX_TICKS = 400;

    private GameInput() {}

    private static Pending pending;
    private static Drag drag;
    private static long tick;

    private record Pending(long deadline, BooleanSupplier release, JsonObject result, CompletableFuture<JsonObject> done) {}

    private static int parseModifiers(JsonObject request) {
        JsonElement element = request.get("modifiers");
        if (element == null || element.isJsonNull()) {
            return 0;
        }
        if (!element.isJsonArray()) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "'modifiers' must be an array of strings");
        }
        int mask = 0;
        JsonArray array = element.getAsJsonArray();
        for (JsonElement item : array) {
            if (!item.isJsonPrimitive() || !item.getAsJsonPrimitive().isString()) {
                throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "'modifiers' must be an array of strings");
            }
            mask |= switch (item.getAsString().toLowerCase(Locale.ROOT)) {
                case "shift" -> InputConstants.MOD_SHIFT;
                case "ctrl", "control" -> InputConstants.MOD_CONTROL;
                case "alt" -> InputConstants.MOD_ALT;
                case "super", "meta" -> InputConstants.MOD_SUPER;
                default -> throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Unknown modifier: " + item.getAsString());
            };
        }
        return mask;
    }

    static long timeoutMs(JsonObject body) {
        if (!body.has("timeoutMs")) {
            return 30_000L;
        }
        double timeout = number(body, "timeoutMs");
        if (timeout < 1 || timeout > 120_000 || timeout != (int) timeout) {
            throw invalid("Expected 1..120000 ms");
        }
        return (long) timeout;
    }

    public static JsonObject execute(JsonObject body) {
        long timeout = timeoutMs(body);
        Minecraft mc = Minecraft.getInstance();
        CompletableFuture<JsonObject> done = new CompletableFuture<>();
        mc.execute(() -> {
            if (done.isDone()) {
                return;
            }
            try {
                dispatch(mc, body, done);
            } catch (RuntimeException ex) {
                done.completeExceptionally(ex);
            }
        });
        try {
            return done.get(timeout, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            done.cancel(false);
            throw BridgeException.timeout("Timed out waiting for client input");
        } catch (InterruptedException e) {
            done.cancel(false);
            Thread.currentThread().interrupt();
            throw BridgeException.internal("Interrupted while waiting for client input");
        } catch (ExecutionException e) {
            if (e.getCause() instanceof RuntimeException ex) {
                throw ex;
            }
            throw BridgeException.internal("Client input failed");
        }
    }

    public static void tick(Minecraft mc) {
        tick++;
        if (drag != null) {
            Drag active = drag;
            try {
                active.advance(mc);
            } catch (RuntimeException ex) {
                drag = null;
                active.done.completeExceptionally(ex);
            }
            return;
        }
        Pending current = pending;
        if (current == null || (tick < current.deadline && !current.done.isCancelled())) {
            return;
        }
        pending = null;
        try {
            current.release.getAsBoolean();
            finish(mc, current.result, current.done);
        } catch (RuntimeException ex) {
            current.done.completeExceptionally(ex);
        }
    }

    static boolean busy() {
        return pending != null || drag != null;
    }

    private static void dispatch(Minecraft mc, JsonObject body, CompletableFuture<JsonObject> done) {
        if (busy() || Navigation.busy()) {
            throw BridgeException.conflict("INPUT_BUSY", "Another input is active");
        }
        boolean mouse = switch (string(body, "action", "key")) {
            case "key" -> false;
            case "mouse" -> true;
            default -> throw invalid("Expected key or mouse");
        };
        String mode = string(body, "mode", mouse ? "click" : "press");
        boolean typing = !mouse && "type".equals(string(body, "key", null));
        if (body.has("text") && !typing) {
            throw invalid("text requires key type");
        }
        if (mouse && mode.equals("drag")) {
            startDrag(mc, body, done);
            return;
        }
        if (body.has("points")) {
            throw invalid("points requires mouse drag");
        }
        int ticks = switch (mode) {
            case "press", "release" -> 0;
            case "click" -> {
                if (!mouse) {
                    throw invalid("click requires mouse");
                }
                yield 0;
            }
            case "hold" -> {
                double value = number(body, "ticks");
                if (value < 1 || value > MAX_TICKS || value != (int) value) {
                    throw invalid("Expected 1 to " + MAX_TICKS + " whole ticks");
                }
                yield (int) value;
            }
            default -> throw invalid("Unsupported input mode");
        };
        if (ticks == 0 && body.has("ticks")) {
            throw invalid("ticks requires hold");
        }

        JsonObject result = new JsonObject();
        result.addProperty("mode", mode);
        Screen screen = mc.gui.screen();
        if (typing) {
            if (!mode.equals("press") || body.has("modifiers") || body.has("repeat")) {
                throw invalid("key type requires press without modifiers or repeat");
            }
            String text = string(body, "text", null);
            if (text.isEmpty()) {
                throw invalid("Expected non-empty text");
            }
            if (screen == null) {
                throw BridgeException.conflict(Protocol.NO_SCREEN, "Typing requires a GUI");
            }
            mc.keyboardHandler.textInput(mc.getWindow().handle(), text);
            result.addProperty("key", "type");
            result.addProperty("ticks", 0);
            result.addProperty("handled", true);
            finish(mc, result, done);
            return;
        }
        int modifiers = parseModifiers(body);
        Input input = mouse ? mouse(mc, screen, body, modifiers, result) : keyboard(mc, screen, body, modifiers, result);

        if (screen == null) {
            if (mc.player == null || mc.level == null) {
                throw BridgeException.conflict(Protocol.NO_SCREEN, "No screen or player is available");
            }
            if (!mode.equals("release")) {
                ticks = Math.max(1, ticks);
            }
        }
        result.addProperty("ticks", ticks);
        boolean handled = mode.equals("release") ? input.release.getAsBoolean() : input.press.getAsBoolean();
        result.addProperty("handled", handled);
        if (ticks > 0) {
            pending = new Pending(tick + ticks, input.release, result, done);
        } else {
            if (mode.equals("click")) {
                input.release.getAsBoolean();
            }
            finish(mc, result, done);
        }
    }

    private record Input(BooleanSupplier press, BooleanSupplier release) {}

    public static void moveCursor(Minecraft mc, Screen screen, double x, double y) {
        Window window = mc.getWindow();
        mc.setLastInputType(InputType.MOUSE);
        mc.mouseHandler.setIgnoreFirstMove();
        mc.mouseHandler.onMove(window.handle(), x * window.getScreenWidth() / window.getGuiScaledWidth(),
                y * window.getScreenHeight() / window.getGuiScaledHeight(), 0, 0);
        screen.mouseMoved(x, y);
        screen.afterMouseMove();
    }

    private static MouseButtonEvent point(Screen screen, JsonObject p, MouseButtonInfo info) {
        double x = number(p, "x");
        double y = number(p, "y");
        if (x < 0 || y < 0 || x >= screen.width || y >= screen.height) {
            throw invalid("Outside GUI bounds");
        }
        return new MouseButtonEvent(x, y, info);
    }

    private static void startDrag(Minecraft mc, JsonObject body, CompletableFuture<JsonObject> done) {
        Screen screen = mc.gui.screen();
        if (screen == null) {
            throw BridgeException.conflict(Protocol.NO_SCREEN, "Drag requires a GUI");
        }
        JsonElement points = body.get("points");
        if (points == null || !points.isJsonArray() || points.getAsJsonArray().isEmpty()) {
            throw invalid("Expected drag points");
        }
        int count = points.getAsJsonArray().size();
        double interval = body.has("ticks") ? number(body, "ticks") : 1;
        if (interval < 1 || interval != (int) interval || interval * count > MAX_TICKS) {
            throw invalid("Expected whole ticks per point and at most " + MAX_TICKS + " ticks total");
        }
        String name = string(body, "button", "left");
        MouseButtonInfo info = new MouseButtonInfo(button(name), parseModifiers(body));
        MouseButtonEvent[] path = new MouseButtonEvent[count + 1];
        path[0] = point(screen, body, info);
        for (int i = 0; i < count; i++) {
            JsonElement p = points.getAsJsonArray().get(i);
            if (!p.isJsonObject()) {
                throw invalid("Expected drag point {x,y}");
            }
            path[i + 1] = point(screen, p.getAsJsonObject(), info);
        }
        moveCursor(mc, screen, path[0].x(), path[0].y());
        if (mc.gui.screen() != screen) {
            throw BridgeException.conflict("DRAG_CANCELLED", "Screen changed before drag");
        }
        if (!mouseClicked(screen, path[0])) {
            if (mc.gui.screen() == screen) {
                mouseReleased(screen, path[0]);
            }
            throw BridgeException.unprocessable(Protocol.NOT_CLICKABLE, "Drag start not handled");
        }
        drag = new Drag(screen, path, (int) interval, tick, done);
    }

    private record Drag(Screen screen, MouseButtonEvent[] path, int interval, long start,
                        CompletableFuture<JsonObject> done) {
        void advance(Minecraft mc) {
            int elapsed = (int) (tick - start);
            int index = elapsed / interval;
            if (done.isCancelled() || mc.gui.screen() != screen) {
                drag = null;
                done.completeExceptionally(BridgeException.conflict("DRAG_CANCELLED", "Screen changed during drag"));
                if (mc.gui.screen() == screen) {
                    mouseReleased(screen, path[(elapsed - 1) / interval]);
                }
                return;
            }
            if (elapsed % interval != 0) {
                return;
            }
            MouseButtonEvent current = path[index];
            MouseButtonEvent previous = path[index - 1];
            try {
                moveCursor(mc, screen, current.x(), current.y());
                if (mc.gui.screen() == screen) {
                    ScreenInput.mouseDragged(screen, current, current.x() - previous.x(), current.y() - previous.y());
                }
                if (mc.gui.screen() != screen) {
                    throw BridgeException.conflict("DRAG_CANCELLED", "Screen changed during drag");
                }
                if (index < path.length - 1) {
                    return;
                }
                drag = null;
                JsonObject result = new JsonObject();
                result.addProperty("mode", "drag");
                result.addProperty("points", index);
                result.addProperty("ticks", elapsed);
                result.addProperty("handled", mouseReleased(screen, current));
                finish(mc, result, done);
            } catch (RuntimeException ex) {
                done.completeExceptionally(ex);
                if (drag != null) {
                    drag = null;
                    if (mc.gui.screen() == screen) {
                        mouseReleased(screen, current);
                    }
                }
            }
        }
    }

    private static int button(String name) {
        return switch (name) {
            case "left" -> InputConstants.MOUSE_BUTTON_LEFT;
            case "middle" -> InputConstants.MOUSE_BUTTON_MIDDLE;
            case "right" -> InputConstants.MOUSE_BUTTON_RIGHT;
            default -> throw invalid("Expected left, middle or right");
        };
    }

    public static boolean mouseClicked(Screen screen, MouseButtonEvent event) {
        screen.afterMouseAction();
        return ScreenInput.mouseClicked(screen, event);
    }

    public static boolean mouseReleased(Screen screen, MouseButtonEvent event) {
        return ScreenInput.mouseReleased(screen, event);
    }

    private static Input mouse(Minecraft mc, Screen screen, JsonObject body, int modifiers, JsonObject result) {
        BooleanSupplier press;
        BooleanSupplier release;
        String name = string(body, "button", "left");
        int button = button(name);
        result.addProperty("button", name);
        if (screen != null) {
            double x = number(body, "x");
            double y = number(body, "y");
            if (x < 0 || y < 0 || x >= screen.width || y >= screen.height) {
                throw invalid("Outside GUI bounds");
            }
            MouseButtonEvent event = new MouseButtonEvent(x, y, new MouseButtonInfo(button, modifiers));
            moveCursor(mc, screen, x, y);
            if (mc.gui.screen() != screen) {
                throw BridgeException.conflict("SCREEN_CHANGED", "Screen changed before mouse input");
            }
            press = () -> mouseClicked(screen, event);
            release = () -> mc.gui.screen() == screen && mouseReleased(screen, event);
        } else {
            if (body.has("x") || body.has("y")) {
                throw invalid("HUD mouse input uses the crosshair");
            }
            InputConstants.Key key = InputConstants.Type.MOUSE.getOrCreate(button);
            press = () -> {
                KeyMapping.set(key, true);
                KeyMapping.click(key);
                return true;
            };
            release = () -> {
                KeyMapping.set(key, false);
                return true;
            };
        }
        return new Input(press, release);
    }

    private static Input keyboard(Minecraft mc, Screen screen, JsonObject body, int modifiers, JsonObject result) {
        BooleanSupplier press;
        BooleanSupplier release;
        String name = string(body, "key", null);
        ClientKeys.KeyInput key = switch (name.toLowerCase(Locale.ROOT)) {
            case "shift" -> new ClientKeys.KeyInput(InputConstants.KEY_LSHIFT, SDLKeycode.SDLK_LSHIFT);
            case "ctrl", "control" -> new ClientKeys.KeyInput(InputConstants.KEY_LCONTROL, SDLKeycode.SDLK_LCTRL);
            case "alt" -> new ClientKeys.KeyInput(InputConstants.KEY_LALT, SDLKeycode.SDLK_LALT);
            case "f1" -> new ClientKeys.KeyInput(InputConstants.KEY_F1, SDLKeycode.SDLK_F1);
            case "f5" -> new ClientKeys.KeyInput(InputConstants.KEY_F5, SDLKeycode.SDLK_F5);
            default -> ClientKeys.resolve(name);
        };
        result.addProperty("key", name);
        JsonElement repeat = body.get("repeat");
        if (repeat != null && !repeat.isJsonNull() && (!repeat.isJsonPrimitive() || !repeat.getAsJsonPrimitive().isBoolean())) {
            throw invalid("Expected boolean repeat");
        }
        boolean repeating = repeat != null && !repeat.isJsonNull() && repeat.getAsBoolean();
        KeyEvent event = new KeyEvent(key.scancode(), key.keycode(), modifiers, repeating);
        KeyEvent up = new KeyEvent(key.scancode(), key.keycode(), modifiers, false);
        if (screen != null) {
            press = () -> {
                screen.afterKeyboardAction();
                return ScreenInput.keyPressed(screen, event);
            };
            release = () -> mc.gui.screen() == screen && ScreenInput.keyReleased(screen, up);
        } else {
            long window = mc.getWindow().handle();
            press = () -> {
                mc.keyboardHandler.keyPress(window, repeating ? InputConstants.REPEAT : InputConstants.PRESS, event);
                return true;
            };
            release = () -> {
                if (mc.gui.screen() == null) {
                    mc.keyboardHandler.keyPress(window, InputConstants.RELEASE, up);
                } else {
                    KeyMapping.set(InputConstants.getKey(up), false);
                }
                return true;
            };
        }
        return new Input(press, release);
    }

    private static void finish(Minecraft mc, JsonObject result, CompletableFuture<JsonObject> done) {
        Screen after = mc.gui.screen();
        result.addProperty("screenAfter", after == null ? null : after.getClass().getSimpleName());
        result.addProperty("success", true);
        result.addProperty("reason", "ok");
        done.complete(result);
    }

    private static String string(JsonObject body, String field, String fallback) {
        JsonElement value = body.get(field);
        if (value == null && fallback != null) {
            return fallback;
        }
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw invalid("Expected string: " + field);
        }
        return value.getAsString();
    }

    private static double number(JsonObject body, String field) {
        JsonElement value = body.get(field);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()
                || !Double.isFinite(value.getAsDouble())) {
            throw invalid("Expected number: " + field);
        }
        return value.getAsDouble();
    }

    private static BridgeException invalid(String reason) {
        return BridgeException.badRequest(Protocol.INVALID_REQUEST, reason);
    }
}
