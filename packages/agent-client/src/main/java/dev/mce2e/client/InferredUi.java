package dev.mce2e.client;

import com.google.gson.JsonObject;
import dev.mce2e.protocol.Api;
import dev.mce2e.protocol.BridgeException;
import dev.mce2e.protocol.Protocol;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.component.ItemLore;

final class InferredUi {
    private static final Set<String> STRINGS = Set.of("kind", "labelKey", "text", "id", "path", "sprite");
    private static final Set<String> NUMBERS = Set.of("slot", "x", "y");
    private static final Set<String> DRAW_ONLY = Set.of("text", "tooltip", "rect", "sprite");

    private InferredUi() {}

    static Map<String, ?> execute(Screen screen, JsonObject request) {
        var filters = selectors(request);
        String op = request.has("op") ? request.get("op").getAsString() : "read";
        if (!Set.of("read", "hover", "click").contains(op)) return rejected("unsupported_action");
        if (screen == null) return rejected("no_screen");
        if (!op.equals("read") && filters.size() == 2 && filters.containsKey("x")) {
            return interact(screen, filters, op);
        }
        var snapshot = ClientUiTree.snapshot(screen);
        var elements = new ArrayList<Map<String, Object>>();
        collect(screen, snapshot.root(), elements);
        elements.addAll(RenderCapture.elements(screen));
        if (filters.isEmpty()) {
            if (!op.equals("read")) return rejected("missing_selector");
            return Map.of("success", true, "screen", snapshot.screen(), "title", snapshot.title(),
                    "menuType", menuType(screen), "elements", elements, "drawTruncated", RenderCapture.drawTruncated(screen));
        }
        var matches = candidates(elements, filters, op, screen.width, screen.height);
        if (matches.isEmpty()) return rejected("not_found");
        if (matches.size() != 1) return rejected("ambiguous");
        var element = matches.getFirst();
        if (op.equals("read")) return Map.of("success", true, "element", element);
        if (op.equals("click") && element.containsKey("id")) {
            var node = ClientUiTree.semantic(screen, (String) element.get("id"));
            var result = ClientBridge.operate(screen, node, request);
            if (!Boolean.TRUE.equals(result.get("success"))) return result;
            return Map.of("success", true, "element", element);
        }
        return interact(screen, element, op);
    }

    static List<Map<String, Object>> candidates(List<Map<String, Object>> elements, Map<String, Object> filters,
                                                 String op, int screenWidth, int screenHeight) {
        var matches = elements.stream().filter(e -> e.entrySet().containsAll(filters.entrySet())).toList();
        var explicit = matches.stream().filter(e -> "explicit".equals(e.get("source"))).toList();
        if (!explicit.isEmpty()) matches = explicit;
        if (op.equals("read") || matches.size() < 2) return matches;
        var usable = matches.stream().filter(e -> {
            if (op.equals("click") && e.containsKey("id")) return Boolean.TRUE.equals(e.get("actionable"));
            return rejection(e, op, screenWidth, screenHeight) == null;
        }).toList();
        return usable.isEmpty() ? matches : usable;
    }

    private static Map<String, Object> selectors(JsonObject request) {
        var filters = new LinkedHashMap<String, Object>();
        for (var field : request.entrySet()) {
            String key = field.getKey();
            var value = field.getValue();
            if (value.isJsonPrimitive()) {
                var primitive = value.getAsJsonPrimitive();
                if (primitive.isString() && (STRINGS.contains(key) || key.equals("op"))) {
                    if (!key.equals("op")) filters.put(key, value.getAsString());
                    continue;
                }
                if (primitive.isNumber() && NUMBERS.contains(key)) {
                    try {
                        filters.put(key, value.getAsBigDecimal().intValueExact());
                        continue;
                    } catch (ArithmeticException | NumberFormatException e) {
                        throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Expected integer: " + key);
                    }
                }
            }
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Invalid infer field: " + key);
        }
        if (filters.get("slot") instanceof Integer index && index < 0) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Negative slot");
        }
        if (filters.containsKey("x") != filters.containsKey("y")) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Specify both x and y");
        }
        return filters;
    }

    private static String menuType(Screen screen) {
        if (!(screen instanceof MenuAccess<?> access)) return "";
        var menu = access.getMenu();
        try {
            var key = BuiltInRegistries.MENU.getKey(menu.getType());
            if (key != null) return key.toString();
        } catch (UnsupportedOperationException ignored) {
            // Requiring a registered type would exclude the player inventory.
        }
        return ClientUiTree.typeName(menu.getClass());
    }

    private static void collect(Screen screen, Api.UiNode node, List<Map<String, Object>> elements) {
        if (!node.kind().equals("screen") || node.semantic() != null) {
            var ref = ClientUiTree.findByPath(screen, node.path());
            var widget = ref != null && ref.element() instanceof AbstractWidget w ? w : null;
            var info = node.semantic();
            var entry = new LinkedHashMap<String, Object>();
            entry.put("source", info == null ? "inferred" : "explicit");
            entry.put("kind", node.kind());
            entry.put("type", node.type());
            entry.put("path", node.path());
            entry.put("x", node.x());
            entry.put("y", node.y());
            entry.put("width", node.width());
            entry.put("height", node.height());
            entry.put("visible", node.visible());
            entry.put("enabled", node.enabled());
            entry.put("focused", node.focused());
            if (widget != null) entry.put("hovered", widget.isHovered());
            if (node.labelKey() != null) entry.put("labelKey", node.labelKey());
            if (node.label() != null) {
                entry.put("label", node.label());
                entry.put("text", node.label());
            }
            if (node.value() != null) entry.put("value", node.value());
            if (widget instanceof SlotWidget slotWidget) {
                var slot = slotWidget.slot();
                var stack = slot.getItem();
                entry.put("kind", "slot");
                entry.put("slot", slot.index);
                entry.put("item", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
                entry.put("count", stack.getCount());
                entry.put("name", stack.isEmpty() ? "" : stack.getHoverName().getString());
                entry.put("lore", stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines().stream()
                        .map(Component::getString).toList());
            }
            if (info != null) {
                entry.put("id", info.id());
                entry.put("role", info.role());
                entry.put("name", info.name());
                entry.put("state", info.state());
                entry.put("value", info.value());
                entry.put("actionable", info.actionable());
            }
            elements.add(entry);
        }
        for (var child : node.children()) collect(screen, child, elements);
    }

    private static String rejection(Map<String, Object> element, String op, int screenWidth, int screenHeight) {
        if (Boolean.FALSE.equals(element.get("visible"))) return "not_visible";
        if (op.equals("click") && Boolean.FALSE.equals(element.get("enabled"))) return "not_actionable";
        if (element.get("kind") instanceof String kind && DRAW_ONLY.contains(kind)) return "not_actionable";
        int width = (int) element.getOrDefault("width", 1);
        int height = (int) element.getOrDefault("height", 1);
        if (width <= 0 || height <= 0) return "not_actionable";
        double x = center(element, "x", "width");
        double y = center(element, "y", "height");
        if (x < 0 || y < 0 || x >= screenWidth || y >= screenHeight) return "out_of_range";
        return null;
    }

    private static double center(Map<String, Object> element, String axis, String size) {
        return (int) element.get(axis) + (double) ((int) element.getOrDefault(size, 1) / 2);
    }

    private static Map<String, ?> interact(Screen screen, Map<String, Object> element, String op) {
        String reason = rejection(element, op, screen.width, screen.height);
        if (reason != null) return rejected(reason);
        double x = center(element, "x", "width");
        double y = center(element, "y", "height");
        var mc = Minecraft.getInstance();
        GameInput.moveCursor(mc, screen, x, y);
        if (op.equals("click")) {
            if (mc.gui.screen() != screen) return rejected("screen_changed");
            if (element.containsKey("slot") && screen instanceof AbstractContainerScreen<?> container) {
                var hovered = container.getRawHoveredSlot();
                if (hovered == null || !element.get("slot").equals(hovered.index)) return rejected("not_hovered");
            }
            var event = new MouseButtonEvent(x, y, new MouseButtonInfo(1, 0));
            boolean handled = screen.mouseClicked(event, false);
            if (mc.gui.screen() == screen) screen.mouseReleased(event);
            if (!handled) return rejected("not_actionable");
        }
        return Map.of("success", true, "element", element);
    }

    private static Map<String, ?> rejected(String reason) {
        return Map.of("success", false, "reason", reason);
    }
}
