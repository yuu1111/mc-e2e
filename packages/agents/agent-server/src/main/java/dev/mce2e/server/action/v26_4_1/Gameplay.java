package dev.mce2e.server.action.v26_4_1;

import static dev.mce2e.server.request.RequestFields.optionalFloat;
import static dev.mce2e.server.request.RequestFields.requiredDouble;
import static dev.mce2e.server.request.RequestFields.requiredInt;
import static dev.mce2e.server.request.RequestFields.requiredString;

import com.google.gson.JsonObject;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.http.BridgeException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

public final class Gameplay {
    private Gameplay() {}

    public static Map<String, Object> execute(MinecraftServer server, JsonObject request) {
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        if (players.size() != 1) {
            return Map.of("success", false, "reason", players.isEmpty() ? "no_player" : "multiple_players");
        }
        ServerPlayer player = players.getFirst();
        return switch (requiredString(request, "action")) {
            case "give" -> give(player, request);
            case "teleport" -> teleport(player, request);
            case "position" -> Map.of("success", true, "x", player.getX(), "y", player.getY(), "z", player.getZ(),
                    "grounded", player.onGround());
            default -> throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Expected give, teleport or position");
        };
    }

    private static Map<String, Object> give(ServerPlayer player, JsonObject request) {
        Identifier id = Identifier.tryParse(requiredString(request, "item"));
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) {
            return Map.of("success", false, "reason", "unknown_item");
        }
        ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getValue(id));
        if (stack.isEmpty()) {
            return Map.of("success", false, "reason", "empty_item");
        }
        int count = request.has("count") ? requiredInt(request, "count") : 1;
        if (count < 1 || count > stack.getMaxStackSize()) {
            return Map.of("success", false, "reason", "invalid_count");
        }
        Inventory inventory = player.getInventory();
        int slot;
        if (request.has("slot")) {
            slot = requiredInt(request, "slot");
            if (slot < 0 || slot >= Inventory.INVENTORY_SIZE) {
                return Map.of("success", false, "reason", "invalid_slot");
            }
        } else {
            slot = inventory.getFreeSlot();
            if (slot < 0) {
                return Map.of("success", false, "reason", "inventory_full");
            }
        }
        ItemStack existing = inventory.getItem(slot);
        if (!existing.isEmpty() && (!ItemStack.isSameItemSameComponents(stack, existing)
                || existing.getCount() > stack.getMaxStackSize() - count)) {
            return Map.of("success", false, "reason", "slot_occupied");
        }
        stack.setCount(existing.getCount() + count);
        inventory.setItem(slot, stack);
        inventory.setChanged();
        player.containerMenu.broadcastChanges();
        return Map.of("success", true, "reason", "ok", "item", id.toString(), "count", count, "slot", slot);
    }

    private static Map<String, Object> teleport(ServerPlayer player, JsonObject request) {
        double x = requiredDouble(request, "x");
        double y = requiredDouble(request, "y");
        double z = requiredDouble(request, "z");
        float yaw = optionalFloat(request, "yaw", player.getYRot());
        float pitch = optionalFloat(request, "pitch", player.getXRot());
        ServerLevel level = player.level();
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                || !Float.isFinite(yaw) || !Float.isFinite(pitch) || Math.abs(pitch) > 90
                || !level.isInWorldBounds(BlockPos.containing(x, y, z))) {
            return Map.of("success", false, "reason", "invalid_destination");
        }
        if (!player.teleportTo(level, x, y, z, Set.of(), yaw, pitch, true)) {
            return Map.of("success", false, "reason", "teleport_failed");
        }
        return Map.of("success", true, "reason", "ok", "x", player.getX(), "y", player.getY(), "z", player.getZ(),
                "yaw", player.getYRot(), "pitch", player.getXRot());
    }
}
