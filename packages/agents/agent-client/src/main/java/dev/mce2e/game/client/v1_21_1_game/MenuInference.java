package dev.mce2e.game.client.v1_21_1_game;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.mce2e.game.client.ClientUiTree.ElementRef;
import dev.mce2e.game.client.mixin.ContainerAccess;
import dev.mce2e.protocol.Api;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.SemanticUi.Info;
import dev.mce2e.protocol.http.BridgeException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

final class MenuInference {
    private static final Set<String> STRINGS = Set.of("kind", "labelKey", "text", "id", "path", "sprite", "item", "narration", "type", "inventory", "accepts", "material", "fluid", "background");
    private static final Set<String> NUMBERS = Set.of("slot", "cell", "count", "page", "index", "x", "y");
    private static final Set<String> DRAW_ONLY = Set.of("text", "tooltip", "rect", "sprite", "item", "edit", "gpu");

    private MenuInference() {}

    static Map<String, ?> read(Screen screen, JsonObject request) {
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
            probe = probeStack(item);
            if (probe == null) {
                return rejected("unknown_item");
            }
            if (probe.isEmpty()) {
                return rejected("empty_item");
            }
        }
        collect(screen, snapshot.root(), elements);
        if (screen instanceof AbstractContainerScreen<?> container) {
            slots(container, elements, probe);
        }
        elements.addAll(DrawCapture.elements(screen));
        if (filters.isEmpty() && !all && index == null) {
            if (!op.equals("read")) {
                return rejected("missing_selector");
            }
            return Map.of("success", true, "screen", snapshot.screen(), "title", snapshot.title(),
                    "menuType", menuType(screen), "elements", elements, "drawTruncated", DrawCapture.truncated(screen));
        }
        if (filters.isEmpty() && !op.equals("read")) {
            return rejected("missing_selector");
        }
        List<Map<String, Object>> matches = candidates(elements, filters, center ? "read" : op, screen.width, screen.height);
        if (all) {
            return Map.of("success", true, "elements", matches, "matches", matches.size(),
                    "drawTruncated", DrawCapture.truncated(screen));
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
        Map<String, Object> element = matches.get(0);
        if (op.equals("read")) {
            return Map.of("success", true, "element", element,
                    "drawTruncated", DrawCapture.truncated(screen));
        }
        if (center && Set.of("sprite", "rect", "item", "edit").contains(element.get("kind"))) {
            return interact(screen, element, op, true);
        }
        if (op.equals("click") && element.containsKey("id")) {
            Api.UiNode node = ClientUiTree.semantic(screen, (String) element.get("id"));
            Map<String, ?> result = ClientBridge.operate(screen, node, request);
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

    private static ItemStack probeStack(String item) {
        ResourceLocation key = net.minecraft.resources.ResourceLocation.tryParse(item);
        if (key == null || !BuiltInRegistries.ITEM.containsKey(key)) {
            return null;
        }
        return new ItemStack(BuiltInRegistries.ITEM.get(key));
    }

    private static String itemName(ItemStack stack) {
        return stack.getHoverName().getString();
    }

    private static void release(Screen screen, double x, double y) {
        screen.mouseReleased(x, y, 0);
    }

    private static String menuType(Screen screen) {
        if (!(screen instanceof AbstractContainerScreen<?> access)) {
            return "";
        }
        AbstractContainerMenu menu = menu(access);
        try {
            ResourceLocation key = BuiltInRegistries.MENU.getKey(menu.getType());
            if (key != null) {
                return key.toString();
            }
        } catch (UnsupportedOperationException ignored) {
            // Requiring a registered type would exclude the player inventory.
        }
        return ClientUiTree.typeName(menu.getClass());
    }

    private static boolean playerSlot(Slot slot, LocalPlayer player) {
        return slot.container == player.getInventory();
    }

    private static boolean click(Screen screen, double x, double y) {
        screen.afterMouseAction();
        return screen.mouseClicked(x, y, 0);
    }

    private static AbstractContainerMenu menu(AbstractContainerScreen<?> screen) {
        return screen.getMenu();
    }

    private static void slots(AbstractContainerScreen<?> screen, List<Map<String, Object>> elements,
                              net.minecraft.world.item.ItemStack probe) {
        ContainerAccess access = (ContainerAccess) screen;
        for (Slot slot : menu(screen).slots) {
            LinkedHashMap<String, Object> entry = new LinkedHashMap<String, Object>();
            entry.put("source", "inferred");
            entry.put("x", access.mce2e$leftPos() + slot.x);
            entry.put("y", access.mce2e$topPos() + slot.y);
            entry.put("width", 16);
            entry.put("height", 16);
            entry.put("visible", slot.isActive());
            entry.put("hovered", slot == access.mce2e$hoveredSlot());
            ItemStack stack = slot.getItem();
            entry.put("kind", "slot");
            entry.put("slot", slot.index);
            LocalPlayer player = Minecraft.getInstance().player;
            entry.put("inventory", player != null && playerSlot(slot, player) ? "player" : "menu");
            if (!probe.isEmpty() && slot.isActive() && slot.mayPlace(probe)) {
                entry.put("accepts", Gameplay.itemId(probe));
            }
            entry.put("item", Gameplay.itemId(stack));
            entry.put("count", stack.getCount());
            entry.put("name", stack.isEmpty() ? "" : itemName(stack));
            entry.put("lore", lore(stack));
            elements.add(entry);
        }
    }

    private static void collect(Screen screen, Api.UiNode node, List<Map<String, Object>> elements) {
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
                entry.put("hovered", hovered(widget));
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
            collect(screen, child, elements);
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
            if (mc.screen != screen) {
                return rejected("screen_changed");
            }
            boolean handled = click(screen, x, y);
            if (mc.screen == screen) {
                release(screen, x, y);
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

    private static List<String> lore(ItemStack stack) {
        return stack.getOrDefault(net.minecraft.core.component.DataComponents.LORE,
                net.minecraft.world.item.component.ItemLore.EMPTY).lines().stream().map(Component::getString).toList();
    }

    private static boolean hovered(AbstractWidget widget) {
        return widget.isHovered();
    }
}
