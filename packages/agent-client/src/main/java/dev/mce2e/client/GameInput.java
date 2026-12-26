package dev.mce2e.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import dev.mce2e.protocol.BridgeException;
import dev.mce2e.protocol.Protocol;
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

final class GameInput {
    private GameInput() {}

    private static Pending pending;
    private static long tick;

    private record Pending(long deadline, BooleanSupplier release, JsonObject result, CompletableFuture<JsonObject> done) {}

    static JsonObject execute(JsonObject body) {
        Minecraft mc = Minecraft.getInstance();
        CompletableFuture<JsonObject> done = new CompletableFuture<>();
        mc.execute(() -> {
            if (done.isDone()) return;
            try {
                dispatch(mc, body, done);
            } catch (RuntimeException ex) {
                done.completeExceptionally(ex);
            }
        });
        try {
            return done.get(Protocol.CLIENT_TIMEOUT_MS + 6_000L, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            done.cancel(false);
            throw BridgeException.timeout("Timed out waiting for client input");
        } catch (InterruptedException e) {
            done.cancel(false);
            Thread.currentThread().interrupt();
            throw BridgeException.internal("Interrupted while waiting for client input");
        } catch (ExecutionException e) {
            if (e.getCause() instanceof RuntimeException ex) throw ex;
            throw BridgeException.internal("Client input failed");
        }
    }

    static void tick(Minecraft mc) {
        tick++;
        Pending current = pending;
        if (current == null || (tick < current.deadline && !current.done.isCancelled())) return;
        pending = null;
        try {
            current.release.getAsBoolean();
            finish(mc, current.result, current.done);
        } catch (RuntimeException ex) {
            current.done.completeExceptionally(ex);
        }
    }

    static boolean busy() {
        return pending != null;
    }

    private static void dispatch(Minecraft mc, JsonObject body, CompletableFuture<JsonObject> done) {
        if (busy() || Navigation.busy()) throw BridgeException.conflict("INPUT_BUSY", "Another input is active");
        boolean mouse = switch (string(body, "action", "key")) {
            case "key" -> false;
            case "mouse" -> true;
            default -> throw invalid("Expected key or mouse");
        };
        String mode = string(body, "mode", mouse ? "click" : "press");
        int ticks = switch (mode) {
            case "press", "release" -> 0;
            case "click" -> {
                if (!mouse) throw invalid("click requires mouse");
                yield 0;
            }
            case "hold" -> {
                double value = number(body, "ticks");
                if (value < 1 || value > 120 || value != (int) value) throw invalid("Expected 1 to 120 whole ticks");
                yield (int) value;
            }
            default -> throw invalid("Unsupported input mode");
        };
        if (ticks == 0 && body.has("ticks")) throw invalid("ticks requires hold");

        JsonObject result = new JsonObject();
        result.addProperty("mode", mode);
        Screen screen = mc.gui.screen();
        int modifiers = ClientBridge.parseModifiers(body);
        Input input = mouse ? mouse(mc, screen, body, modifiers, result) : keyboard(mc, screen, body, modifiers, result);

        if (screen == null) {
            if (mc.player == null || mc.level == null) {
                throw BridgeException.conflict(Protocol.NO_SCREEN, "No screen or player is available");
            }
            if (!mode.equals("release")) ticks = Math.max(1, ticks);
        }
        result.addProperty("ticks", ticks);
        boolean handled = mode.equals("release") ? input.release.getAsBoolean() : input.press.getAsBoolean();
        result.addProperty("handled", handled);
        if (ticks > 0) {
            pending = new Pending(tick + ticks, input.release, result, done);
        } else {
            if (mode.equals("click")) input.release.getAsBoolean();
            finish(mc, result, done);
        }
    }

    private record Input(BooleanSupplier press, BooleanSupplier release) {}

    private static Input mouse(Minecraft mc, Screen screen, JsonObject body, int modifiers, JsonObject result) {
        BooleanSupplier press;
        BooleanSupplier release;
        String name = string(body, "button", "left");
        int button = switch (name) {
            case "left" -> InputConstants.MOUSE_BUTTON_LEFT;
            case "middle" -> InputConstants.MOUSE_BUTTON_MIDDLE;
            case "right" -> InputConstants.MOUSE_BUTTON_RIGHT;
            default -> throw invalid("Expected left, middle or right");
        };
        result.addProperty("button", name);
        if (screen != null) {
            double x = number(body, "x");
            double y = number(body, "y");
            if (x < 0 || y < 0 || x >= screen.width || y >= screen.height) throw invalid("Outside GUI bounds");
            MouseButtonEvent event = new MouseButtonEvent(x, y, new MouseButtonInfo(button, modifiers));
            mc.setLastInputType(InputType.MOUSE);
            press = () -> screen.mouseClicked(event, false);
            release = () -> mc.gui.screen() == screen && screen.mouseReleased(event);
        } else {
            if (body.has("x") || body.has("y")) throw invalid("HUD mouse input uses the crosshair");
            // MouseHandler.onButton would try to grab the OS cursor before forwarding the click.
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
            press = () -> screen.keyPressed(event);
            release = () -> mc.gui.screen() == screen && screen.keyReleased(up);
        } else {
            long window = mc.getWindow().handle();
            press = () -> {
                mc.keyboardHandler.keyPress(window, repeating ? InputConstants.REPEAT : InputConstants.PRESS, event);
                return true;
            };
            release = () -> {
                if (mc.gui.screen() == null) mc.keyboardHandler.keyPress(window, InputConstants.RELEASE, up);
                else KeyMapping.set(InputConstants.getKey(up), false);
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
        if (value == null && fallback != null) return fallback;
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw invalid("Expected string: " + field);
        }
        return value.getAsString();
    }

    private static double number(JsonObject body, String field) {
        JsonElement value = body.get(field);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()
                || !Double.isFinite(value.getAsDouble())) throw invalid("Expected number: " + field);
        return value.getAsDouble();
    }

    private static BridgeException invalid(String reason) {
        return BridgeException.badRequest(Protocol.INVALID_REQUEST, reason);
    }
}
