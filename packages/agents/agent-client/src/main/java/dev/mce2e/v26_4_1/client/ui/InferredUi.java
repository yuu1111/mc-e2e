package dev.mce2e.v26_4_1.client.ui;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.mce2e.client.input.GameInput;
import dev.mce2e.client.mixin.SlotAccess;
import dev.mce2e.client.ui.ClientUiTree.ElementRef;
import dev.mce2e.protocol.Api;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.SemanticUi.Info;
import dev.mce2e.protocol.http.BridgeException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

final class InferredUi {
    private static final Set<String> STRINGS = Set.of("kind", "labelKey", "text", "id", "path", "sprite", "item", "narration", "type", "inventory", "accepts", "material", "fluid", "background");
    private static final Set<String> NUMBERS = Set.of("slot", "cell", "count", "page", "index", "x", "y");
    private static final Set<String> DRAW_ONLY = Set.of("text", "tooltip", "rect", "sprite", "item", "edit", "gpu");
    private static final java.util.regex.Pattern PAGE = java.util.regex.Pattern.compile("([1-9][0-9]{0,8})/([1-9][0-9]{0,8})");

    private InferredUi() {}

    static Map<String, ?> execute(Screen screen, JsonObject request) {
        Map<String, Object> filters = selectors(request);
        boolean center = Boolean.TRUE.equals(filters.remove("center"));
        boolean all = Boolean.TRUE.equals(filters.remove("all"));
        Integer index = (Integer) filters.remove("index");
        String op = request.has("op") ? request.get("op").getAsString() : "read";
        if (center && (op.equals("read") || !filters.containsKey("kind"))) {
            return rejected("invalid_center");
        }
        if (all && (!op.equals("read") || index != null)) {
            return rejected("invalid_all");
        }
        if (!Set.of("read", "hover", "click").contains(op)) {
            return rejected("unsupported_action");
        }
        if (screen == null) {
            return rejected("no_screen");
        }
        if (!op.equals("read") && filters.size() == 2 && filters.containsKey("x")) {
            if (index != null) {
                return rejected("invalid_index");
            }
            return interact(screen, filters, op);
        }
        Api.ScreenSnapshot snapshot = ClientUiTree.snapshot(screen);
        ArrayList<Map<String, Object>> elements = new ArrayList<Map<String, Object>>();
        ItemStack probe = net.minecraft.world.item.ItemStack.EMPTY;
        if (filters.get("accepts") instanceof String item) {
            Identifier key = net.minecraft.resources.Identifier.tryParse(item);
            if (key == null || !BuiltInRegistries.ITEM.containsKey(key)) {
                return rejected("unknown_item");
            }
            probe = new net.minecraft.world.item.ItemStack(BuiltInRegistries.ITEM.getValue(key));
            if (probe.isEmpty()) {
                return rejected("empty_item");
            }
        }
        collect(screen, snapshot.root(), elements, probe);
        for (Map<String, Object> element : RenderCapture.elements(screen)) {
            elements.add(withPage(element));
        }
        if (filters.isEmpty() && !all && index == null) {
            if (!op.equals("read")) {
                return rejected("missing_selector");
            }
            return Map.of("success", true, "screen", snapshot.screen(), "title", snapshot.title(),
                    "menuType", menuType(screen), "elements", elements, "drawTruncated", RenderCapture.drawTruncated(screen));
        }
        if (filters.isEmpty() && !op.equals("read")) {
            return rejected("missing_selector");
        }
        List<Map<String, Object>> matches = candidates(elements, filters, center ? "read" : op, screen.width, screen.height);
        if (all) {
            return Map.of("success", true, "elements", matches, "matches", matches.size(),
                    "drawTruncated", RenderCapture.drawTruncated(screen));
        }
        if (index != null) {
            if (index >= matches.size()) {
                return rejected("not_found");
            }
            matches = List.of(matches.get(index));
        }
        if (matches.isEmpty()) {
            return rejected("not_found");
        }
        if (matches.size() != 1) {
            return rejected("ambiguous");
        }
        Map<String, Object> element = matches.getFirst();
        if (op.equals("read")) {
            return Map.of("success", true, "element", element,
                    "drawTruncated", RenderCapture.drawTruncated(screen));
        }
        if (center && Set.of("sprite", "rect", "item", "edit").contains(element.get("kind"))) {
            return interact(screen, element, op, true);
        }
        if (op.equals("click") && element.containsKey("id")) {
            Api.UiNode node = ClientUiTree.semantic(screen, (String) element.get("id"));
            Map<String, ?> result = UiActions.operate(screen, node, request);
            if (!Boolean.TRUE.equals(result.get("success"))) {
                return result;
            }
            return Map.of("success", true, "element", element);
        }
        return interact(screen, element, op);
    }

    static List<Map<String, Object>> candidates(List<Map<String, Object>> elements, Map<String, Object> filters,
                                                 String op, int screenWidth, int screenHeight) {
        List<Map<String, Object>> matches = elements.stream().filter(e -> e.entrySet().containsAll(filters.entrySet())).toList();
        List<Map<String, Object>> explicit = matches.stream().filter(e -> "explicit".equals(e.get("source"))).toList();
        if (!explicit.isEmpty()) {
            matches = explicit;
        }
        if (op.equals("read") || matches.size() < 2) {
            return matches;
        }
        List<Map<String, Object>> usable = matches.stream().filter(e -> {
            if (op.equals("click") && e.containsKey("id")) {
                return Boolean.TRUE.equals(e.get("actionable"));
            }
            return rejection(e, op, screenWidth, screenHeight) == null;
        }).toList();
        return usable.isEmpty() ? matches : usable;
    }

    static Map<String, Object> withPage(Map<String, Object> element) {
        if (!"text".equals(element.get("kind"))) {
            return element;
        }
        Matcher page = PAGE.matcher((String) element.get("text"));
        if (!page.matches()) {
            return element;
        }
        int current = Integer.parseInt(page.group(1));
        int total = Integer.parseInt(page.group(2));
        if (current > total) {
            return element;
        }
        LinkedHashMap<String, Object> result = new LinkedHashMap<>(element);
        result.put("page", current);
        result.put("pages", total);
        return result;
    }

    private static Map<String, Object> selectors(JsonObject request) {
        LinkedHashMap<String, Object> filters = new LinkedHashMap<String, Object>();
        for (Map.Entry<String, JsonElement> field : request.entrySet()) {
            String key = field.getKey();
            JsonElement value = field.getValue();
            if (value.isJsonPrimitive()) {
                JsonPrimitive primitive = value.getAsJsonPrimitive();
                if (primitive.isBoolean() && (key.equals("center") || key.equals("all"))) {
                    filters.put(key, primitive.getAsBoolean());
                    continue;
                }
                if (primitive.isString() && (STRINGS.contains(key) || key.equals("op"))) {
                    if (!key.equals("op")) {
                        filters.put(key, value.getAsString());
                    }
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
        for (String name : List.of("slot", "index", "count", "page", "cell")) {
            if (filters.get(name) instanceof Integer n && n < (name.equals("page") ? 1 : 0)) {
                throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Invalid " + name);
            }
        }
        if (filters.containsKey("x") != filters.containsKey("y")) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Specify both x and y");
        }
        return filters;
    }

    private static String menuType(Screen screen) {
        if (!(screen instanceof MenuAccess<?> access)) {
            return "";
        }
        AbstractContainerMenu menu = access.getMenu();
        try {
            Identifier key = BuiltInRegistries.MENU.getKey(menu.getType());
            if (key != null) {
                return key.toString();
            }
        } catch (UnsupportedOperationException ignored) {
            // Requiring a registered type would exclude the player inventory.
        }
        return ClientUiTree.typeName(menu.getClass());
    }

    private static void collect(Screen screen, Api.UiNode node, List<Map<String, Object>> elements,
                                net.minecraft.world.item.ItemStack probe) {
        if (!node.kind().equals("screen") || node.semantic() != null) {
            ElementRef ref = ClientUiTree.findByPath(screen, node.path());
            AbstractWidget widget = ref != null && ref.element() instanceof AbstractWidget w ? w : null;
            Info info = node.semantic();
            LinkedHashMap<String, Object> entry = new LinkedHashMap<String, Object>();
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
            if (widget != null) {
                entry.put("hovered", widget.isHovered());
            }
            if (widget != null) {
                Accessibility.append(widget, entry);
            }
            if (node.labelKey() != null) {
                entry.put("labelKey", node.labelKey());
            }
            if (node.label() != null) {
                entry.put("label", node.label());
                entry.put("text", node.label());
            }
            if (node.value() != null) {
                entry.put("value", node.value());
            }
            if (widget instanceof SlotWidget slotWidget) {
                Slot slot = slotWidget.slot();
                ItemStack stack = slot.getItem();
                entry.put("kind", "slot");
                entry.put("slot", slot.index);
                LocalPlayer player = Minecraft.getInstance().player;
                entry.put("inventory", player != null && slot.container == player.getInventory() ? "player" : "menu");
                if (!probe.isEmpty() && slot.isActive() && slot.mayPlace(probe)) {
                    entry.put("accepts", BuiltInRegistries.ITEM.getKey(probe.getItem()).toString());
                }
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
        for (Api.UiNode child : node.children()) {
            collect(screen, child, elements, probe);
        }
    }

    private static String rejection(Map<String, Object> element, String op, int screenWidth, int screenHeight) {
        return rejection(element, op, screenWidth, screenHeight, false);
    }

    private static String rejection(Map<String, Object> element, String op, int screenWidth, int screenHeight, boolean draw) {
        if (Boolean.FALSE.equals(element.get("visible"))) {
            return "not_visible";
        }
        if (op.equals("click") && Boolean.FALSE.equals(element.get("enabled"))) {
            return "not_actionable";
        }
        if (!draw && element.get("kind") instanceof String kind && DRAW_ONLY.contains(kind)) {
            return "not_actionable";
        }
        int width = (int) element.getOrDefault("width", 1);
        int height = (int) element.getOrDefault("height", 1);
        if (width <= 0 || height <= 0) {
            return "not_actionable";
        }
        double x = center(element, "x", "width");
        double y = center(element, "y", "height");
        if (x < 0 || y < 0 || x >= screenWidth || y >= screenHeight) {
            return "out_of_range";
        }
        return null;
    }

    private static double center(Map<String, Object> element, String axis, String size) {
        return (int) element.get(axis) + (double) ((int) element.getOrDefault(size, 1) / 2);
    }

    private static Map<String, ?> interact(Screen screen, Map<String, Object> element, String op) {
        return interact(screen, element, op, false);
    }

    private static Map<String, ?> interact(Screen screen, Map<String, Object> element, String op, boolean draw) {
        String reason = rejection(element, op, screen.width, screen.height, draw);
        if (reason != null) {
            return rejected(reason);
        }
        double x = center(element, "x", "width");
        double y = center(element, "y", "height");
        Minecraft mc = Minecraft.getInstance();
        GameInput.moveCursor(mc, screen, x, y);
        if (op.equals("click")) {
            if (mc.gui.screen() != screen) {
                return rejected("screen_changed");
            }
            if (element.containsKey("slot") && screen instanceof AbstractContainerScreen<?> container) {
                SlotWidget hovered = ((SlotAccess) container).mce2e$getHoveredSlot();
                if (hovered == null || !element.get("slot").equals(hovered.slot().index)) {
                    return rejected("not_hovered");
                }
            }
            MouseButtonEvent event = new MouseButtonEvent(x, y, new MouseButtonInfo(1, 0));
            boolean handled = GameInput.mouseClicked(screen, event);
            if (mc.gui.screen() == screen) {
                GameInput.mouseReleased(screen, event);
            }
            if (!handled) {
                return rejected("not_actionable");
            }
        }
        return Map.of("success", true, "element", element);
    }

    private static Map<String, ?> rejected(String reason) {
        return Map.of("success", false, "reason", reason);
    }
}
