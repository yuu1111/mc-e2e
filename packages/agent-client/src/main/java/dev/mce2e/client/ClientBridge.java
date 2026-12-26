package dev.mce2e.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.mce2e.protocol.Api;
import dev.mce2e.protocol.BinaryResponse;
import dev.mce2e.protocol.BridgeException;
import dev.mce2e.protocol.BridgeHttpServer;
import dev.mce2e.protocol.MainThreadExecutor;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.ShotOptions;
import com.mojang.blaze3d.platform.InputConstants;
import java.lang.reflect.Field;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.InputType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.renderer.Lightmap;
import net.minecraft.core.BlockPos;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.FirstPersonHandsAndItems;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;

final class ClientBridge {
    private ClientBridge() {}

    static void registerRoutes(BridgeHttpServer server, ScreenshotService screenshotService, FootingRender footing) {
        Minecraft minecraft = Minecraft.getInstance();
        MainThreadExecutor mainThread = new MainThreadExecutor(minecraft::execute, Protocol.CLIENT_TIMEOUT_MS);
        server.register("GET", "/state", request -> state(mainThread, footing));
        dev.mce2e.protocol.GameEvents.register(server, true, ClientLogs.stream());
        FrameControl.register(server, mainThread);
        server.register("POST", "/resize", request -> DisplayResize.execute(request, mainThread));
        server.register("POST", "/goto", request -> ServerActions.navigate(request, mainThread));
        server.register("GET", "/screen", request -> screen(mainThread));
        server.register("POST", "/infer", request -> mainThread.call(() -> InferredUi.execute(minecraft.gui.screen(), request)));
        VideoRecorder.register(server, screenshotService);
        server.register("POST", "/semantic", request -> mainThread.call(() -> {
            String id = requiredString(request, "id");
            Screen screen = minecraft.gui.screen();
            var node = screen == null ? null : ClientUiTree.semantic(screen, id);
            if (request.has("op")) return operate(screen, node, request);
            return node == null ? Map.of("success", false, "reason", "not_found")
                    : Map.of("success", true, "semantic", node.semantic(), "path", node.path());
        }));
        server.register("POST", "/click", request -> mainThread.call(() -> {
            if (request.has("id") && request.size() == 1) {
                var screen = currentScreen();
                var node = ClientUiTree.semantic(screen, requiredString(request, "id"));
                if (node != null && node.path().startsWith("virtual/")) {
                    request.addProperty("op", "click");
                    return operate(screen, node, request);
                }
            }
            return click(request);
        }));
        server.register("POST", "/text", request -> text(mainThread, request));
        server.register("POST", "/key", request -> input("key", request));
        server.register("POST", "/mouse", request -> input("mouse", request));
        server.register("POST", "/gameplay", request -> {
            String action = requiredString(request, "action");
            return switch (action) {
                case "give", "teleport" -> ServerActions.send(request, mainThread);
                case "look", "move", "interact", "place", "dig", "attack" -> Gameplay.execute(request);
                default -> throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Unknown gameplay action");
            };
        });
        server.register("POST", "/observe", Gameplay::observe);
        server.register("GET", "/packs", request -> mainThread.call(() -> ClientPacks.loaded(minecraft)));
        Observation.register(server);
        server.register("POST", "/screenshot", request -> screenshot(screenshotService, request));
        server.register("POST", "/quit", request -> quit(mainThread));
        server.register("POST", "/world/create", new IntegratedWorldCreator(minecraft)::create);
        server.register("POST", "/toasts/clear", request -> clearToasts(mainThread));
        server.register("POST", "/hud/vignette/settle", request -> settleVignette(mainThread));
    }

    private static JsonObject clearToasts(MainThreadExecutor mainThread) {
        return mainThread.call(() -> {
            Minecraft.getInstance().gui.toastManager().clear();
            JsonObject result = new JsonObject();
            result.addProperty("cleared", true);
            return result;
        });
    }

    private static JsonObject settleVignette(MainThreadExecutor mainThread) {
        return mainThread.call(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            JsonObject result = new JsonObject();
            if (minecraft.player == null || minecraft.level == null) {
                result.addProperty("settled", false);
                return result;
            }
            BlockPos pos = BlockPos.containing(minecraft.player.getX(), minecraft.player.getEyeY(), minecraft.player.getZ());
            float levelBrightness = Lightmap.getBrightness(minecraft.level.dimensionType(), minecraft.level.getMaxLocalRawBrightness(pos));
            float target = Math.clamp(1.0F - levelBrightness, 0.0F, 1.0F);
            minecraft.gui.hud.vignetteBrightness = target;
            result.addProperty("settled", true);
            result.addProperty("vignetteBrightness", target);
            return result;
        });
    }

    private static JsonObject quit(MainThreadExecutor mainThread) {
        return mainThread.call(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            minecraft.execute(minecraft::stop);
            JsonObject result = new JsonObject();
            result.addProperty("stopping", true);
            return result;
        });
    }

    private static BinaryResponse screenshot(ScreenshotService screenshotService, JsonObject request) {
        int settleFrames = optionalInt(request, "settleFrames", 1, 0, Protocol.MAX_SETTLE_FRAMES);
        boolean freezePanorama = optionalBoolean(request, "freezePanorama", false);
        ShotOptions options;
        try {
            options = ShotOptions.parse(request);
        } catch (IllegalArgumentException failure) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, failure.getMessage());
        }
        return screenshotService.capture(settleFrames, freezePanorama, options);
    }

    private static Api.ClientState state(MainThreadExecutor mainThread, FootingRender footing) {
        return mainThread.call(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            Screen screen = minecraft.gui.screen();
            int loadedChunks = 0;
            int maxChunks = 0;
            if (minecraft.level != null && minecraft.level.getChunkSource() instanceof ClientChunkCache chunkCache) {
                loadedChunks = chunkCache.getLoadedChunksCount();
                maxChunks = chunkCache.getMaxChunksCount();
            }
            int renderDistance = minecraft.options.getEffectiveRenderDistance();
            int expectedChunks = (2 * renderDistance + 1) * (2 * renderDistance + 1);
            boolean chunksLoaded = loadedChunks >= expectedChunks;
            boolean sectionQueueEmpty = minecraft.levelRenderer.sectionRenderDispatcher() == null
                    || minecraft.levelRenderer.sectionRenderDispatcher().isQueueEmpty();
            boolean playerSectionCompiled = minecraft.player != null
                    && minecraft.levelRenderer.isSectionCompiledAndVisible(minecraft.player.blockPosition(), 0L);
            return new Api.ClientState(
                    minecraft.level != null,
                    screen == null ? null : screen.getClass().getSimpleName(),
                    screen == null ? null : screen.getTitle().getString(),
                    minecraft.player == null ? null : minecraft.player.getName().getString(),
                    minecraft.level == null ? null : minecraft.level.dimension().identifier().toString(),
                    minecraft.getSingleplayerServer() != null,
                    minecraft.gui.overlay() == null ? null : minecraft.gui.overlay().getClass().getSimpleName(),
                    minecraft.player == null ? null : minecraft.player.getX(),
                    minecraft.player == null ? null : minecraft.player.getY(),
                    minecraft.player == null ? null : minecraft.player.getZ(),
                    minecraft.player == null ? null : minecraft.player.getYRot(),
                    minecraft.player == null ? null : minecraft.player.getXRot(),
                    loadedChunks,
                    maxChunks,
                    renderDistance,
                    expectedChunks,
                    chunksLoaded,
                    sectionQueueEmpty,
                    playerSectionCompiled,
                    footing.rendered(minecraft),
                    titleFadeComplete(screen),
                    firstPersonSettled(minecraft),
                    notificationsClear(minecraft),
                    HeadlessMode.requested(),
                    HeadlessMode.windowHidden(minecraft),
                    HeadlessMode.windowFocused(minecraft),
                    HeadlessMode.windowMouseGrabbed(minecraft),
                    HeadlessMode.windowMouseRelativeMode(minecraft)
            );
        });
    }

    private static boolean firstPersonSettled(Minecraft minecraft) {
        if (minecraft.player == null) {
            return true;
        }
        try {
            FirstPersonHandsAndItems hands = minecraft.player.firstPersonHandsAndItems();
            Field mainHandHeight = FirstPersonHandsAndItems.class.getDeclaredField("mainHandHeight");
            Field oldMainHandHeight = FirstPersonHandsAndItems.class.getDeclaredField("oMainHandHeight");
            Field offHandHeight = FirstPersonHandsAndItems.class.getDeclaredField("offHandHeight");
            Field oldOffHandHeight = FirstPersonHandsAndItems.class.getDeclaredField("oOffHandHeight");
            Field toolHighlightTimer = Hud.class.getDeclaredField("toolHighlightTimer");
            mainHandHeight.setAccessible(true);
            oldMainHandHeight.setAccessible(true);
            offHandHeight.setAccessible(true);
            oldOffHandHeight.setAccessible(true);
            toolHighlightTimer.setAccessible(true);
            boolean heightsSettled = mainHandHeight.getFloat(hands) >= 0.999F
                    && oldMainHandHeight.getFloat(hands) >= 0.999F
                    && offHandHeight.getFloat(hands) >= 0.999F
                    && oldOffHandHeight.getFloat(hands) >= 0.999F;
            boolean notSwinging = minecraft.player.getCurrentSwing() == null;
            boolean attackReady = minecraft.player.getAttackStrengthScale(1.0F) >= 0.999F;
            boolean tooltipSettled = toolHighlightTimer.getInt(minecraft.gui.hud) <= 0;
            return heightsSettled && notSwinging && attackReady && tooltipSettled;
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    private static boolean notificationsClear(Minecraft minecraft) {
        try {
            ToastManager manager = minecraft.gui.toastManager();
            Field visibleToasts = ToastManager.class.getDeclaredField("visibleToasts");
            Field queued = ToastManager.class.getDeclaredField("queued");
            visibleToasts.setAccessible(true);
            queued.setAccessible(true);
            return ((Collection<?>) visibleToasts.get(manager)).isEmpty()
                    && ((Collection<?>) queued.get(manager)).isEmpty();
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    private static boolean titleFadeComplete(Screen screen) {
        if (!(screen instanceof TitleScreen)) {
            return true;
        }
        try {
            Field fading = TitleScreen.class.getDeclaredField("fading");
            fading.setAccessible(true);
            return !fading.getBoolean(screen);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    private static Api.ScreenSnapshot screen(MainThreadExecutor mainThread) {
        return mainThread.call(() -> {
            Screen screen = currentScreen();
            return ClientUiTree.snapshot(screen);
        });
    }

    static Map<String, ?> operate(Screen screen, Api.UiNode node, JsonObject request) {
        if (node == null) return rejected("not_found");
        if (!node.semantic().actionable()) return rejected("not_actionable");
        String op = requiredString(request, "op");
        int amount = 0;
        String target = "";
        switch (op) {
            case "set", "scroll" -> {
                var n = request.get("amount");
                if (n == null || !n.isJsonPrimitive() || !n.getAsJsonPrimitive().isNumber()) return rejected("invalid_amount");
                try {
                    amount = n.getAsBigDecimal().intValueExact();
                } catch (ArithmeticException | NumberFormatException e) {
                    return rejected("invalid_amount");
                }
            }
            case "drag" -> {
                target = requiredString(request, "target");
                if (ClientUiTree.semantic(screen, target) == null) return rejected("target_not_found");
            }
            case "click" -> {}
            default -> { return rejected("unsupported_action"); }
        }
        if (node.kind().equals("virtual")) {
            for (var region : dev.mce2e.protocol.SemanticUi.regions(screen)) {
                if (!region.info().id().equals(node.semantic().id())) continue;
                if (!region.info().actionable()) return rejected("not_actionable");
                String reason = region.handler().apply(op, amount, target);
                return reason == null ? Map.of("success", true, "id", node.semantic().id(), "op", op) : rejected(reason);
            }
            return rejected("not_found");
        }
        if (!op.equals("click")) return rejected("unsupported_action");
        JsonObject selector = new JsonObject();
        selector.addProperty("path", node.path());
        return Map.of("success", true, "click", click(selector));
    }

    private static Map<String, ?> rejected(String reason) {
        return Map.of("success", false, "reason", reason);
    }

    private static Api.ClickResult click(JsonObject request) {
        Minecraft minecraft = Minecraft.getInstance();
        Screen screen = currentScreen();
        TargetSelector selector;
        if (request.has("id")) {
            if (request.has("path") || request.has("label") || request.has("labelKey")) {
                throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Choose only one selector");
            }
            var node = ClientUiTree.semantic(screen, requiredString(request, "id"));
            if (node == null) throw BridgeException.notFound(Protocol.ELEMENT_NOT_FOUND, "Semantic element not found");
            if (!node.semantic().actionable()) throw BridgeException.unprocessable(Protocol.ELEMENT_DISABLED, "Not actionable");
            selector = new TargetSelector(node.path(), null, null);
        } else {
            selector = TargetSelector.parse(request);
        }
        if (selector.path() != null && selector.path().startsWith("virtual/")) {
            String id = selector.path().substring("virtual/".length());
            var node = ClientUiTree.semantic(screen, id);
            if (node == null || !node.path().equals(selector.path())) {
                throw BridgeException.notFound(Protocol.ELEMENT_NOT_FOUND, "Virtual element not found");
            }
            var action = new JsonObject();
            action.addProperty("op", "click");
            var result = operate(screen, node, action);
            if (!Boolean.TRUE.equals(result.get("success"))) {
                throw BridgeException.unprocessable(Protocol.NOT_CLICKABLE, "Virtual click rejected: " + result.get("reason"));
            }
            return new Api.ClickResult(node.path(), node.type(), node.label(), currentScreenName());
        }
        ClientUiTree.ElementRef target = ClientUiTree.resolve(screen, selector.path(), selector.label(), selector.labelKey());
        GuiEventListener element = target.element();
        if (element == screen) {
            throw BridgeException.unprocessable(Protocol.NOT_CLICKABLE, "Target is not a clickable element");
        }
        if (element instanceof AbstractWidget widget && !widget.isActive()) {
            throw BridgeException.unprocessable(Protocol.ELEMENT_DISABLED, "Target element is disabled or not visible");
        }
        ScreenRectangle rectangle = element.getRectangle();
        if (rectangle.width() <= 0 || rectangle.height() <= 0) {
            throw BridgeException.unprocessable(Protocol.NOT_CLICKABLE, "Target element has no clickable area");
        }
        double x = rectangle.left() + rectangle.width() / 2.0;
        double y = rectangle.top() + rectangle.height() / 2.0;
        MouseButtonEvent event = new MouseButtonEvent(x, y, new MouseButtonInfo(1, 0));
        minecraft.setLastInputType(InputType.MOUSE);
        boolean handled = element.mouseClicked(event, false);
        if (!handled) {
            throw BridgeException.unprocessable(Protocol.NOT_CLICKABLE, "Target element did not handle the click");
        }
        if (minecraft.gui.screen() == screen) {
            if (element.shouldTakeFocusAfterInteraction()) {
                focusWithAncestors(screen, target.path(), element);
            }
            element.mouseReleased(event);
        }
        return new Api.ClickResult(target.path(), target.type(), target.label(), currentScreenName());
    }

    private static Api.TextResult text(MainThreadExecutor mainThread, JsonObject request) {
        TargetSelector selector = TargetSelector.parse(request);
        String text = requiredString(request, "text");
        return mainThread.call(() -> {
            Screen screen = currentScreen();
            ClientUiTree.ElementRef target = ClientUiTree.resolve(screen, selector.path(), selector.label(), selector.labelKey());
            if (!(target.element() instanceof EditBox editBox)) {
                throw BridgeException.unprocessable(Protocol.NOT_TEXT_INPUT, "Target element is not a text input");
            }
            if (!editBox.isActive()) {
                throw BridgeException.unprocessable(Protocol.ELEMENT_DISABLED, "Target element is disabled or not visible");
            }
            screen.setFocused(editBox);
            editBox.setValue(text);
            return new Api.TextResult(target.path(), target.type(), editBox.getValue());
        });
    }

    private static JsonObject input(String action, JsonObject request) {
        request.addProperty("action", action);
        return GameInput.execute(request);
    }

    private static void focusWithAncestors(Screen screen, String path, GuiEventListener element) {
        String parentPath = path;
        GuiEventListener child = element;
        while (true) {
            int slash = parentPath.lastIndexOf('/');
            if (slash < 0) {
                return;
            }
            parentPath = parentPath.substring(0, slash);
            ClientUiTree.ElementRef parentRef = ClientUiTree.findByPath(screen, parentPath);
            if (parentRef == null || !(parentRef.element() instanceof ContainerEventHandler container)) {
                return;
            }
            container.setFocused(child);
            child = container;
        }
    }

    private static Screen currentScreen() {
        Screen screen = Minecraft.getInstance().gui.screen();
        if (screen == null) {
            throw BridgeException.conflict(Protocol.NO_SCREEN, "No screen is currently open");
        }
        return screen;
    }

    private static String currentScreenName() {
        Screen screen = Minecraft.getInstance().gui.screen();
        return screen == null ? null : screen.getClass().getSimpleName();
    }

    static int parseModifiers(JsonObject request) {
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

    private static String requiredString(JsonObject request, String name) {
        String value = optionalString(request, name);
        if (value == null) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Missing required string field '" + name + "'");
        }
        return value;
    }

    private static String optionalString(JsonObject request, String name) {
        JsonElement element = request.get(name);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Field '" + name + "' must be a string");
        }
        return element.getAsString();
    }

    private static boolean optionalBoolean(JsonObject request, String name, boolean defaultValue) {
        JsonElement element = request.get(name);
        if (element == null || element.isJsonNull()) {
            return defaultValue;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isBoolean()) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Field '" + name + "' must be a boolean");
        }
        return element.getAsBoolean();
    }

    private static int optionalInt(JsonObject request, String name, int defaultValue, int min, int max) {
        JsonElement element = request.get(name);
        if (element == null || element.isJsonNull()) {
            return defaultValue;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Field '" + name + "' must be an integer");
        }
        int value;
        try {
            value = element.getAsInt();
        } catch (NumberFormatException e) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Field '" + name + "' must be an integer");
        }
        if (value < min || value > max) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Field '" + name + "' must be between " + min + " and " + max);
        }
        return value;
    }

    private record TargetSelector(String path, String label, String labelKey) {
        static TargetSelector parse(JsonObject request) {
            String path = optionalString(request, "path");
            String label = optionalString(request, "label");
            String labelKey = optionalString(request, "labelKey");
            int specified = (path == null ? 0 : 1) + (label == null ? 0 : 1) + (labelKey == null ? 0 : 1);
            if (specified != 1) {
                throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Specify exactly one of 'path', 'label', or 'labelKey'");
            }
            if (path != null && path.isBlank()) {
                throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "'path' must not be empty");
            }
            if (label != null && label.isBlank()) {
                throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "'label' must not be empty");
            }
            if (labelKey != null && labelKey.isBlank()) {
                throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "'labelKey' must not be empty");
            }
            return new TargetSelector(path, label, labelKey);
        }
    }
}
