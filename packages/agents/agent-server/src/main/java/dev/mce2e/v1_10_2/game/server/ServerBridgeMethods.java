package dev.mce2e.v1_10_2.game.server;

class ServerBridgeMethods {
    private static int mainSlots(Inventory inventory) {
        return inventory.items.length;
    }

    private static Api.PlayerInfo playerInfo(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Inventory inventory = inventory(player);
        Map<String, String> items = new LinkedHashMap<>();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack == null || stack.stackSize <= 0) {
                continue;
            }
            ResourceLocation id = itemKey(stack.getItem());
            String item = id == null ? "unknown" : id.toString();
            items.put(slotName(i), stack.stackSize == 1 ? item : item + " " + stack.stackSize);
        }
        Vec3 coordinates = player.position();
        return new Api.PlayerInfo(
                playerName(player),
                player.getUUID().toString(),
                dimensionId(level).toString(),
                coordinates.x,
                coordinates.y,
                coordinates.z,
                yaw(player),
                pitch(player),
                player.gameMode.getGameModeForPlayer().getName(),
                player.getHealth(),
                player.getAttackStrengthScale(0.0F) >= 1.0F,
                player.getFoodData().getFoodLevel(),
                player.getFoodData().getSaturationLevel(),
                inventory.selected,
                Map.copyOf(items)
        );
    }

    private static Map<String, Object> give(ServerPlayer player, JsonObject request) {
        ResourceLocation id = parseKey(requiredString(request, "item"));
        if (id == null || !hasItem(id)) {
            return Map.of("success", false, "reason", "unknown_item");
        }
        ItemStack stack = new ItemStack(item(id));
        if (stack.getItem() == null) {
            return Map.of("success", false, "reason", "empty_item");
        }
        int count = request.has("count") ? requiredInt(request, "count") : 1;
        if (count < 1 || count > stack.getMaxStackSize()) {
            return Map.of("success", false, "reason", "invalid_count");
        }
        Inventory inventory = inventory(player);
        int slot;
        if (request.has("slot")) {
            slot = requiredInt(request, "slot");
            if (slot < 0 || slot >= mainSlots(inventory)) {
                return Map.of("success", false, "reason", "invalid_slot");
            }
        } else {
            slot = inventory.getFreeSlot();
            if (slot < 0) {
                return Map.of("success", false, "reason", "inventory_full");
            }
        }
        ItemStack existing = inventory.getItem(slot);
        if (existing != null && (!canStack(stack, existing)
                || existing.stackSize > stack.getMaxStackSize() - count)) {
            return Map.of("success", false, "reason", "slot_occupied");
        }
        stack.stackSize = (existing == null ? 0 : existing.stackSize) + count;
        inventory.setItem(slot, stack);
        inventory.setChanged();
        player.containerMenu.broadcastChanges();
        return Map.of("success", true, "reason", "ok", "item", id.toString(), "count", count, "slot", slot);
    }
}
