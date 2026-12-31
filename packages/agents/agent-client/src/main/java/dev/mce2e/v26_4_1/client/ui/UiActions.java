package dev.mce2e.v26_4_1.client.ui;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce2e.client.request.RequestFields;
import dev.mce2e.protocol.Api;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.SemanticUi.Region;
import dev.mce2e.protocol.execution.MainThreadExecutor;
import dev.mce2e.protocol.http.BridgeException;
import dev.mce2e.protocol.http.BridgeHttpServer;
import dev.mce2e.shared.ClientHud;
import java.util.Map;
import net.minecraft.client.InputType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;

public final class UiActions {
    private UiActions() {}

    public static void register(BridgeHttpServer server, MainThreadExecutor mainThread) {
        Minecraft minecraft = Minecraft.getInstance();
        server.register("GET", "/screen", request -> screen(mainThread));
        server.register("POST", "/infer", request -> mainThread.call(() -> {
            Screen screen = ClientHud.INSTANCE.screen(minecraft);
            return InferredUi.execute(screen, request);
        }));
        server.register("POST", "/semantic", request -> mainThread.call(() -> {
            String id = RequestFields.requiredString(request, "id");
            Screen screen = ClientHud.INSTANCE.screen(minecraft);
            Api.UiNode node = screen == null ? null : ClientUiTree.semantic(screen, id);
            if (request.has("op")) {
                return operate(screen, node, request);
            }
            return node == null ? Map.of("success", false, "reason", "not_found")
                    : Map.of("success", true, "semantic", node.semantic(), "path", node.path());
        }));
        server.register("POST", "/click", request -> mainThread.call(() -> {
            if (request.has("id") && request.size() == 1) {
                Screen screen = currentScreen();
                Api.UiNode node = ClientUiTree.semantic(screen, RequestFields.requiredString(request, "id"));
                if (node != null && node.path().startsWith("virtual/")) {
                    request.addProperty("op", "click");
                    return operate(screen, node, request);
                }
            }
            return click(request);
        }));
        server.register("POST", "/text", request -> text(mainThread, request));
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
        String op = RequestFields.requiredString(request, "op");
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
                target = RequestFields.requiredString(request, "target");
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
            Api.UiNode node = ClientUiTree.semantic(screen, RequestFields.requiredString(request, "id"));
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
        if (ClientHud.INSTANCE.screen(minecraft) == screen) {
            if (element.shouldTakeFocusAfterInteraction()) {
                focusWithAncestors(screen, target.path(), element);
            }
            element.mouseReleased(event);
        }
        return new Api.ClickResult(target.path(), target.type(), target.label(), currentScreenName());
    }

    private static Api.TextResult text(MainThreadExecutor mainThread, JsonObject request) {
        TargetSelector selector = TargetSelector.parse(request);
        String text = RequestFields.requiredString(request, "text");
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
        Screen screen = ClientHud.INSTANCE.screen(Minecraft.getInstance());
        if (screen == null) {
            throw BridgeException.conflict(Protocol.NO_SCREEN, "No screen is currently open");
        }
        return screen;
    }

    private static String currentScreenName() {
        Screen screen = ClientHud.INSTANCE.screen(Minecraft.getInstance());
        return screen == null ? null : screen.getClass().getSimpleName();
    }

    private record TargetSelector(String path, String label, String labelKey) {
        static TargetSelector parse(JsonObject request) {
            String path = RequestFields.optionalString(request, "path");
            String label = RequestFields.optionalString(request, "label");
            String labelKey = RequestFields.optionalString(request, "labelKey");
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
