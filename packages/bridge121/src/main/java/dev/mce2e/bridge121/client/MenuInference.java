package dev.mce2e.bridge121.client;

import com.google.gson.JsonObject;
import dev.mce2e.protocol.Api;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;

final class MenuInference {
    static Map<String, ?> read(Screen screen, JsonObject request) {
        if (screen == null) return reject("no_screen");
        if (request.has("op") && !request.get("op").getAsString().equals("read")) return reject("unsupported_action");
        var entries = new ArrayList<Map<String, Object>>();
        var tree = ClientUiTree.snapshot(screen);
        add(tree.root(), entries);
        String menuType = "";
        if (screen instanceof AbstractContainerScreen<?> container) {
            var menu = container.getMenu();
            if (menu.containerId != 0) menuType = BuiltInRegistries.MENU.getKey(menu.getType()).toString();
            var player = Minecraft.getInstance().player;
            for (var slot : menu.slots) {
                var stack = slot.getItem();
                var entry = new LinkedHashMap<String, Object>();
                entry.put("source", "inferred");
                entry.put("kind", "slot");
                entry.put("slot", slot.index);
                entry.put("inventory", player != null && slot.container == player.getInventory() ? "player" : "menu");
                entry.put("item", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
                entry.put("count", stack.getCount());
                entry.put("name", stack.getHoverName().getString());
                var lore = stack.get(DataComponents.LORE);
                if (lore != null) entry.put("lore", lore.lines().stream().map(Component::getString).toList());
                entries.add(entry);
            }
        }
        var selectors = request.deepCopy();
        selectors.remove("op");
        boolean all = selectors.has("all") && selectors.remove("all").getAsBoolean();
        if (selectors.size() == 0 && !all) return Map.of("success", true, "screen", tree.screen(),
                "menuType", menuType, "title", tree.title(), "elements", entries);
        var matches = entries.stream().filter(e -> selectors.entrySet().stream().allMatch(field ->
                e.containsKey(field.getKey()) && field.getValue().isJsonPrimitive()
                        && field.getValue().getAsString().equals(e.get(field.getKey()).toString()))).toList();
        if (all) return Map.of("success", true, "elements", matches, "matches", matches.size());
        if (matches.size() != 1) return reject(matches.isEmpty() ? "not_found" : "ambiguous");
        return Map.of("success", true, "element", matches.getFirst());
    }

    private static void add(Api.UiNode node, List<Map<String, Object>> entries) {
        var entry = new LinkedHashMap<String, Object>();
        entry.put("source", "inferred");
        entry.put("path", node.path());
        entry.put("kind", node.kind());
        if (node.labelKey() != null) entry.put("labelKey", node.labelKey());
        if (node.label() != null) entry.put("text", node.label());
        entries.add(entry);
        node.children().forEach(child -> add(child, entries));
    }

    private static Map<String, ?> reject(String reason) {
        return Map.of("success", false, "reason", reason);
    }
}