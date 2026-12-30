package dev.mce2e.server.fixture.v26_4_1;

import static dev.mce2e.server.request.RequestFields.optionalBoolean;
import static dev.mce2e.server.request.RequestFields.optionalDouble;
import static dev.mce2e.server.request.RequestFields.optionalFloat;
import static dev.mce2e.server.request.RequestFields.optionalInt;
import static dev.mce2e.server.request.RequestFields.optionalObject;
import static dev.mce2e.server.request.RequestFields.optionalString;
import static dev.mce2e.server.request.RequestFields.requiredDouble;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.http.BridgeException;
import dev.mce2e.server.inventory.InventorySlots;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSetHealthPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

final class PlayerFixture {
    private PlayerFixture() {}

    static void apply(MinecraftServer server, JsonObject options) {
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        if (players.isEmpty()) {
            throw BridgeException.conflict(Protocol.NO_PLAYER, "No player is online");
        }
        JsonObject position = optionalObject(options, "position");
        Double x = position == null ? null : requiredDouble(position, "x");
        Double y = position == null ? null : requiredDouble(position, "y");
        Double z = position == null ? null : requiredDouble(position, "z");
        JsonObject rotation = optionalObject(options, "rotation");
        Float yaw = rotation == null ? null : optionalFloat(rotation, "yaw", 0.0F);
        Float pitch = rotation == null ? null : optionalFloat(rotation, "pitch", 0.0F);
        String gameModeName = optionalString(options, "gameMode");
        GameType gameType = null;
        if (gameModeName != null) {
            gameType = GameType.byName(gameModeName, null);
            if (gameType == null) {
                throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Unknown game mode '" + gameModeName + "'");
            }
        }
        Double healthValue = optionalDouble(options, "health");
        Integer food = optionalInt(options, "food");
        Double saturationValue = optionalDouble(options, "saturation");
        Integer selectedSlot = optionalInt(options, "selectedSlot");
        JsonObject inventory = optionalObject(options, "inventory");
        Boolean clearInventory = optionalBoolean(options, "clearInventory");
        boolean shouldClear = clearInventory != null ? clearInventory : inventory != null;
        Map<Integer, ItemStack> stacks = new LinkedHashMap<>();
        if (inventory != null) {
            for (Map.Entry<String, JsonElement> entry : inventory.entrySet()) {
                if (!entry.getValue().isJsonPrimitive() || !entry.getValue().getAsJsonPrimitive().isString()) {
                    throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "inventory items must be strings");
                }
                stacks.put(InventorySlots.index(entry.getKey()), parseItem(entry.getValue().getAsString()));
            }
        }
        for (ServerPlayer player : players) {
            if (position != null || rotation != null) {
                double targetX = x == null ? player.getX() : x;
                double targetY = y == null ? player.getY() : y;
                double targetZ = z == null ? player.getZ() : z;
                float targetYaw = yaw == null ? player.getYRot() : yaw;
                float targetPitch = pitch == null ? player.getXRot() : pitch;
                player.teleportTo(server.overworld(), targetX, targetY, targetZ, Set.of(), targetYaw, targetPitch, true);
            }
            if (gameType != null) {
                player.setGameMode(gameType);
            }
            if (healthValue != null) {
                player.setHealth((float) Math.min(healthValue, player.getMaxHealth()));
            }
            if (food != null) {
                player.getFoodData().setFoodLevel(food);
            }
            if (saturationValue != null) {
                player.getFoodData().setSaturation(saturationValue.floatValue());
            }
            if (shouldClear) {
                player.getInventory().clearContent();
            }
            for (Map.Entry<Integer, ItemStack> entry : stacks.entrySet()) {
                player.getInventory().setItem(entry.getKey(), entry.getValue().copy());
            }
            if (selectedSlot != null) {
                player.getInventory().setSelectedSlot(selectedSlot);
            }
            if (shouldClear || !stacks.isEmpty()) {
                player.inventoryMenu.broadcastChanges();
            }
            player.connection.send(new ClientboundSetHealthPacket(
                    player.getHealth(),
                    player.getFoodData().getFoodLevel(),
                    player.getFoodData().getSaturationLevel()
            ));
        }
    }

    private static ItemStack parseItem(String itemText) {
        String[] parts = itemText.trim().split("\\s+");
        if (parts.length == 0 || parts.length > 2) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Invalid item '" + itemText + "'");
        }
        Identifier id;
        try {
            id = Identifier.parse(parts[0]);
        } catch (RuntimeException e) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Invalid item id '" + parts[0] + "'");
        }
        Item item = BuiltInRegistries.ITEM.getValue(id);
        if (item == null) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Unknown item '" + parts[0] + "'");
        }
        int count = 1;
        if (parts.length == 2) {
            try {
                count = Integer.parseInt(parts[1]);
            } catch (NumberFormatException e) {
                throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Invalid item count '" + parts[1] + "'");
            }
        }
        if (count < 1 || count > 99) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Item count must be between 1 and 99");
        }
        return new ItemStack(item, count);
    }
}
