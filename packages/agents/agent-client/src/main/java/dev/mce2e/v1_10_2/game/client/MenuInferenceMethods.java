package dev.mce2e.v1_10_2.game.client;

class MenuInferenceMethods {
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
        ItemStack probe = null;
        if (filters.get("accepts") instanceof String item) {
            probe = probeStack(item);
            if (probe == null) {
                return rejected("unknown_item");
            }
            if (probe.getItem() == null) {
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
            if (probe != null && slot.isActive() && slot.mayPlace(probe)) {
                entry.put("accepts", Gameplay.itemId(probe));
            }
            entry.put("item", Gameplay.itemId(stack));
            entry.put("count", stack == null ? 0 : stack.stackSize);
            entry.put("name", stack == null || stack.stackSize <= 0 ? "" : itemName(stack));
            entry.put("lore", lore(stack));
            elements.add(entry);
        }
    }

    private static List<String> lore(ItemStack stack) {
        CompoundTag display = stack == null ? null : stack.getSubCompound("display", false);
        if (display == null) {
            return List.of();
        }
        NBTTagList lore = display.getTagList("Lore", 8);
        ArrayList<String> lines = new ArrayList<>();
        for (int i = 0; i < lore.tagCount(); i++) {
            lines.add(lore.getStringTagAt(i));
        }
        return lines;
    }
}
