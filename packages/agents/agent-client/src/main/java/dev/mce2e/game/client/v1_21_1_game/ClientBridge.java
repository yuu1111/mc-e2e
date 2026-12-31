package dev.mce2e.game.client.v1_21_1_game;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.mce2e.client.world.ClientPacks;
import dev.mce2e.protocol.Api;
import dev.mce2e.protocol.SemanticUi.Region;
import dev.mce2e.shared.ClientHud;
import dev.mce2e.shared.ClientWorld;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.execution.MainThreadExecutor;
import dev.mce2e.protocol.http.BinaryResponse;
import dev.mce2e.protocol.http.BridgeException;
import dev.mce2e.protocol.http.BridgeHttpServer;
import dev.mce2e.protocol.snapshot.ShotOptions;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.InputType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import dev.mce2e.protocol.http.BridgeSettings;
import dev.mce2e.game.client.mixin.GuiAccess;
import dev.mce2e.game.client.mixin.TitleAccess;
import dev.mce2e.game.client.mixin.ToastAccess;
import dev.mce2e.game.client.mixin.HandsAccess;
import org.lwjgl.glfw.GLFW;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;

public final class ClientBridge {
    private static volatile boolean requested;
    private static BridgeHttpServer bridge;
    private static ScreenshotService screenshots;
    private static boolean connected;
    private static Screen previousScreen;

    private ClientBridge() {}

    public static void start() {
        requested = true;
    }

    public static void tick() {
        if (!requested) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (bridge == null) {
            mc.options.pauseOnLostFocus = false;
            Path discovery = mc.gameDirectory.toPath().resolve(Protocol.CLIENT_DISCOVERY_FILE);
            BridgeSettings settings = BridgeSettings.fromEnvironment("client", Protocol.ENV_CLIENT_PREFIX, discovery);
            bridge = new BridgeHttpServer(settings, modId(), "0.2.0");
            screenshots = new ScreenshotService(mc);
            try {
                registerRoutes(bridge, screenshots);
                int port = bridge.start();
                com.mojang.logging.LogUtils.getLogger().info("mc-e2e client bridge listening on {}:{}", Protocol.HOST, port);
            } catch (Exception e) {
                stop();
                throw new IllegalStateException("Client bridge startup failed", e);
            }
        }
        boolean playing = mc.level != null && mc.player != null;
        if (playing != connected) {
            connected = playing;
            if (playing) {
                dev.mce2e.protocol.GameEvents.emitClient("world_enter",
                        Map.of("dimension", ClientWorld.dimension(mc)));
            } else {
                dev.mce2e.protocol.GameEvents.emitClient("world_leave", Map.of());
            }
        }
        if (mc.screen != previousScreen) {
            dev.mce2e.protocol.GameEvents.emitClient("screen", Map.of(
                    "from", previousScreen == null ? "" : ClientUiTree.screenName(previousScreen),
                    "to", mc.screen == null ? "" : ClientUiTree.screenName(mc.screen)));
            previousScreen = mc.screen;
        }
        GameInput.tick(mc);
        Gameplay.tick(mc);
        Navigation.tick(mc);
        releaseCursor(mc);
    }

    private static void releaseCursor(Minecraft mc) {
        if (mc.mouseHandler.isMouseGrabbed()) {
            mc.mouseHandler.releaseMouse();
        }
    }

    public static void frame() {
        GameObservation.frame();
        if (screenshots != null) {
            screenshots.frame();
        }
    }

    public static void stop() {
        requested = false;
        if (bridge != null) {
            bridge.stop();
        }
        bridge = null;
        screenshots = null;
    }

    private static void registerRoutes(BridgeHttpServer server, ScreenshotService screenshotService) {
        Minecraft minecraft = Minecraft.getInstance();
        MainThreadExecutor mainThread = new MainThreadExecutor(minecraft::execute, Protocol.CLIENT_TIMEOUT_MS);
        server.register("GET", "/state", request -> state(mainThread));
        GameObservation.register(server, mainThread, screenshotService);
        server.register("POST", "/goto", request -> ServerActions.navigate(request, mainThread));
        server.register("GET", "/screen", request -> screen(mainThread));
        server.register("POST", "/infer", request -> mainThread.call(() -> MenuInference.read(ClientHud.INSTANCE.screen(minecraft), request)));
        server.register("POST", "/semantic", request -> mainThread.call(() -> {
            String id = requiredString(request, "id");
            Screen screen = ClientHud.INSTANCE.screen(minecraft);
            Api.UiNode node = screen == null ? null : ClientUiTree.semantic(screen, id);
            if (request.has("op")) {
                return operate(screen, node, request);
            }
            return node == null ? Map.of("success", false, "reason", "not_found")
                    : Map.of("success", true, "semantic", node.semantic(), "path", node.path());
        }));
        server.register("POST", "/click", request -> mainThread.call(() -> {
            if (request.has("id") && request.entrySet().size() == 1) {
                Screen screen = currentScreen();
                Api.UiNode node = ClientUiTree.semantic(screen, requiredString(request, "id"));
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
        server.register("POST", "/screenshot", request -> screenshot(screenshotService, request));
        server.register("POST", "/quit", request -> quit(mainThread));
        registerWorldRoutes(server, minecraft);
        server.register("POST", "/toasts/clear", request -> clearToasts(mainThread));
        server.register("POST", "/hud/vignette/settle", request -> settleVignette(mainThread));
    }

    private static void registerWorldRoutes(BridgeHttpServer server, Minecraft minecraft) {
        server.register("POST", "/world/create", new IntegratedWorldCreator(minecraft)::create);
    }

    private static JsonObject clearToasts(MainThreadExecutor mainThread) {
        return mainThread.call(() -> {
            ClientHud.INSTANCE.clearToasts(Minecraft.getInstance());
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
            float target = ClientWorld.settleVignette(minecraft);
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

    private static int loadedChunks(Minecraft minecraft) {
        return minecraft.level == null ? 0 : minecraft.level.getChunkSource().getLoadedChunksCount();
    }

    private static String overlayName(Minecraft minecraft) {
        return minecraft.getOverlay() == null ? null : ClientUiTree.screenName(minecraft.getOverlay());
    }

    private static Api.ClientState state(MainThreadExecutor mainThread) {
        return mainThread.call(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            Screen screen = ClientHud.INSTANCE.screen(minecraft);
            int renderDistance = renderDistance(minecraft);
            int expectedChunks = expectedChunks(renderDistance);
            int loadedChunks = loadedChunks(minecraft);
            boolean chunksLoaded = loadedChunks >= expectedChunks;
            boolean sectionQueueEmpty = ClientWorld.sectionQueueEmpty(minecraft);
            boolean playerSectionCompiled = ClientWorld.playerSectionReady(minecraft);
            WindowState window = windowState(minecraft);
            String headless = System.getenv().getOrDefault("MCE2E_HEADLESS", System.getProperty("mce2e.headless", ""));
            return new Api.ClientState(
                    minecraft.level != null,
                    screen == null ? null : ClientUiTree.screenName(screen),
                    screen == null ? null : ClientUiTree.title(screen),
                    playerName(minecraft),
                    ClientWorld.dimension(minecraft),
                    minecraft.getSingleplayerServer() != null,
                    overlayName(minecraft),
                    minecraft.player == null ? null : minecraft.player.position().x,
                    minecraft.player == null ? null : minecraft.player.position().y,
                    minecraft.player == null ? null : minecraft.player.position().z,
                    minecraft.player == null ? null : Gameplay.yaw(minecraft.player),
                    minecraft.player == null ? null : Gameplay.pitch(minecraft.player),
                    loadedChunks,
                    null,
                    renderDistance,
                    expectedChunks,
                    chunksLoaded,
                    sectionQueueEmpty,
                    playerSectionCompiled,
                    null,
                    !(screen instanceof TitleScreen) || titleSettled((TitleAccess) screen),
                    firstPersonSettled(minecraft),
                    notificationsClear(minecraft),
                    headless.equalsIgnoreCase("true") || headless.equalsIgnoreCase("yes") || headless.equals("1"),
                    window.hidden(), window.focused(), window.grabbed(), window.relative()
            );
        });
    }

    private record WindowState(boolean hidden, boolean focused, boolean grabbed, boolean relative) {}

    private static String playerName(Minecraft minecraft) {
        return minecraft.player == null ? null : minecraft.player.getName().getString();
    }

    private static WindowState windowState(Minecraft minecraft) {
        long window = WindowResize.window(minecraft).getWindow();
        return new WindowState(
                GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_VISIBLE) == GLFW.GLFW_FALSE,
                GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_FOCUSED) == GLFW.GLFW_TRUE,
                minecraft.mouseHandler.isMouseGrabbed(),
                GLFW.glfwGetInputMode(window, GLFW.GLFW_CURSOR) == GLFW.GLFW_CURSOR_DISABLED);
    }

    private static boolean firstPersonSettled(Minecraft mc) {
        if (mc.player == null) {
            return true;
        }
        HandsAccess hands = (HandsAccess) mc.gameRenderer.itemInHandRenderer;
        return hands.mce2e$mainHandHeight() >= 0.999F && hands.mce2e$oMainHandHeight() >= 0.999F
                && hands.mce2e$offHandHeight() >= 0.999F && hands.mce2e$oOffHandHeight() >= 0.999F
                && !mc.player.swinging && mc.player.getAttackStrengthScale(1.0F) >= 0.999F
                && ((GuiAccess) mc.gui).mce2e$toolHighlightTimer() <= 0;
    }

    private static Api.ScreenSnapshot screen(MainThreadExecutor mainThread) {
        return mainThread.call(() -> {
            Screen screen = currentScreen();
            return ClientUiTree.snapshot(screen);
        });
    }

    static Map<String, ?> operate(Screen screen, Api.UiNode node, JsonObject request) {
        if (node == null) {
            return rejected("not_found");
        }
        if (!node.semantic().actionable()) {
            return rejected("not_actionable");
        }
        String op = requiredString(request, "op");
        int amount = 0;
        String target = "";
        switch (op) {
            case "set", "scroll" -> {
                JsonElement n = request.get("amount");
                if (n == null || !n.isJsonPrimitive() || !n.getAsJsonPrimitive().isNumber()) {
                    return rejected("invalid_amount");
                }
                try {
                    amount = n.getAsBigDecimal().intValueExact();
                } catch (ArithmeticException | NumberFormatException e) {
                    return rejected("invalid_amount");
                }
            }
            case "drag" -> {
                target = requiredString(request, "target");
                if (ClientUiTree.semantic(screen, target) == null) {
                    return rejected("target_not_found");
                }
            }
            case "click" -> {}
            default -> { return rejected("unsupported_action"); }
        }
        if (node.kind().equals("virtual")) {
            for (Region region : dev.mce2e.protocol.SemanticUi.regions(screen)) {
                if (!region.info().id().equals(node.semantic().id())) {
                    continue;
                }
                if (!region.info().actionable()) {
                    return rejected("not_actionable");
                }
                String reason = region.handler().apply(op, amount, target);
                return reason == null ? Map.of("success", true, "id", node.semantic().id(), "op", op) : rejected(reason);
            }
            return rejected("not_found");
        }
        if (!op.equals("click")) {
            return rejected("unsupported_action");
        }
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
            Api.UiNode node = ClientUiTree.semantic(screen, requiredString(request, "id"));
            if (node == null) {
                throw BridgeException.notFound(Protocol.ELEMENT_NOT_FOUND, "Semantic element not found");
            }
            if (!node.semantic().actionable()) {
                throw BridgeException.unprocessable(Protocol.ELEMENT_DISABLED, "Not actionable");
            }
            selector = new TargetSelector(node.path(), null, null);
        } else {
            selector = TargetSelector.parse(request);
        }
        if (selector.path() != null && selector.path().startsWith("virtual/")) {
            String id = selector.path().substring("virtual/".length());
            Api.UiNode node = ClientUiTree.semantic(screen, id);
            if (node == null || !node.path().equals(selector.path())) {
                throw BridgeException.notFound(Protocol.ELEMENT_NOT_FOUND, "Virtual element not found");
            }
            JsonObject action = new JsonObject();
            action.addProperty("op", "click");
            Map<String, ?> result = operate(screen, node, action);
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
        if (!ClientUiTree.interactive(element)) {
            throw BridgeException.unprocessable(Protocol.ELEMENT_DISABLED, "Target element is disabled or not visible");
        }
        ClientUiTree.Bounds rectangle = ClientUiTree.bounds(element);
        if (rectangle.width() <= 0 || rectangle.height() <= 0) {
            throw BridgeException.unprocessable(Protocol.NOT_CLICKABLE, "Target element has no clickable area");
        }
        double x = rectangle.left() + rectangle.width() / 2.0;
        double y = rectangle.top() + rectangle.height() / 2.0;
        boolean handled = press(minecraft, element, x, y);
        if (!handled) {
            throw BridgeException.unprocessable(Protocol.NOT_CLICKABLE, "Target element did not handle the click");
        }
        if (ClientHud.INSTANCE.screen(minecraft) == screen) {
            focusWithAncestors(screen, target.path(), element);
            release(screen, element, x, y);
        }
        return new Api.ClickResult(target.path(), target.type(), target.label(), currentScreenName());
    }

    private static void release(Screen screen, GuiEventListener element, double x, double y) {
        element.mouseReleased(x, y, 0);
    }

    private static boolean press(Minecraft minecraft, GuiEventListener element, double x, double y) {
        minecraft.setLastInputType(InputType.MOUSE);
        return element.mouseClicked(x, y, 0);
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
            if (!ClientUiTree.enabled(editBox)) {
                throw BridgeException.unprocessable(Protocol.ELEMENT_DISABLED, "Target element is disabled or not visible");
            }
            focus(screen, editBox);
            editBox.setValue(text);
            return new Api.TextResult(target.path(), target.type(), editBox.getValue());
        });
    }

    private static JsonObject input(String action, JsonObject request) {
        request.addProperty("action", action);
        return GameInput.execute(request);
    }

    private static void focusChild(ContainerEventHandler container, GuiEventListener child) {
        container.setFocused(child);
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
            focusChild(container, child);
            child = container;
        }
    }

    private static Screen currentScreen() {
        Screen screen = ClientHud.INSTANCE.screen(Minecraft.getInstance());
        if (screen == null) {
            throw BridgeException.conflict(Protocol.NO_SCREEN, "No screen is currently open");
        }
        return screen;
    }

    private static String currentScreenName() {
        Screen screen = ClientHud.INSTANCE.screen(Minecraft.getInstance());
        return screen == null ? null : ClientUiTree.screenName(screen);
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
            mask |= modifier(item.getAsString());
        }
        return mask;
    }

    private static int modifier(String name) {
        return switch (name.toLowerCase(Locale.ROOT)) {
            case "shift" -> GLFW.GLFW_MOD_SHIFT;
            case "ctrl", "control" -> GLFW.GLFW_MOD_CONTROL;
            case "alt" -> GLFW.GLFW_MOD_ALT;
            case "super", "meta" -> GLFW.GLFW_MOD_SUPER;
            default -> throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Unknown modifier: " + name);
        };
    }

    private static boolean notificationsClear(Minecraft minecraft) {
        ToastAccess toasts = (ToastAccess) minecraft.getToasts();
        return toasts.mce2e$visible().isEmpty() && toasts.mce2e$queued().isEmpty();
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

    static String modId() {
        return "mce2e121";
    }

    private static int renderDistance(Minecraft minecraft) {
        return minecraft.options.getEffectiveRenderDistance();
    }

    private static int expectedChunks(int renderDistance) {
        int[] expected = {0};
        net.minecraft.server.level.ChunkTrackingView.of(new net.minecraft.world.level.ChunkPos(0, 0), renderDistance)
                .forEach(pos -> expected[0]++);
        return expected[0];
    }

    private static boolean titleSettled(TitleAccess title) {
        return !title.mce2e$fading();
    }

    private static void focus(Screen screen, EditBox editBox) {
        screen.setFocused(editBox);
    }
}
