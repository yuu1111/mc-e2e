package dev.mce2e.v26_4_1.server.inventory;

import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.http.BridgeException;

public final class InventorySlots {
    private InventorySlots() {}

    public static int index(String slot) {
        if (slot.startsWith("hotbar.")) {
            return Integer.parseInt(slot.substring("hotbar.".length()));
        }
        if (slot.startsWith("inventory.")) {
            return 9 + Integer.parseInt(slot.substring("inventory.".length()));
        }
        return switch (slot) {
            case "armor.feet" -> 36;
            case "armor.legs" -> 37;
            case "armor.chest" -> 38;
            case "armor.head" -> 39;
            case "offhand" -> 40;
            default -> throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Invalid inventory slot '" + slot + "'");
        };
    }

    public static String name(int index) {
        if (index >= 0 && index <= 8) {
            return "hotbar." + index;
        }
        if (index >= 9 && index <= 35) {
            return "inventory." + (index - 9);
        }
        return switch (index) {
            case 36 -> "armor.feet";
            case 37 -> "armor.legs";
            case 38 -> "armor.chest";
            case 39 -> "armor.head";
            case 40 -> "offhand";
            case 41 -> "body";
            case 42 -> "saddle";
            default -> "slot." + index;
        };
    }
}
