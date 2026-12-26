package dev.mce2e.server;

import static dev.mce2e.server.ServerBridge.requiredInt;
import static dev.mce2e.server.ServerBridge.requiredString;

import com.google.gson.JsonObject;
import dev.mce2e.protocol.BridgeException;
import dev.mce2e.protocol.Protocol;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.storage.TagValueOutput;

final class ServerRead {
    private ServerRead() {}

    static Map<String, ?> read(MinecraftServer server, JsonObject request) {
        var projection = new NbtProjection(request);
        var players = server.getPlayerList().getPlayers();
        if (players.size() != 1) return failure("single_player_required");
        var player = players.getFirst();
        var level = player.level();
        try {
            return switch (requiredString(request, "target")) {
                case "world" -> {
                    var data = server.getWorldData();
                    var tag = data.createTag(data.getSinglePlayerUUID());
                    yield projection.success(Map.of(
                            "dimension", level.dimension().identifier().toString(),
                            "difficulty", data.getDifficulty().getSerializedName(),
                            "tickFrozen", server.tickRateManager().isFrozen(),
                            "gameTime", level.getGameTime(),
                            "dayTime", level.getOverworldClockTime(),
                            "nbt", projection.project(tag)));
                }
                case "player" -> projection.success(entityState(player, projection));
                case "entity" -> {
                    Entity entity = findEntity(player, request);
                    yield entity == null ? failure("entity_not_found") : projection.success(entityState(entity, projection));
                }
                case "blockEntity" -> {
                    var pos = new BlockPos(requiredInt(request, "x"), requiredInt(request, "y"), requiredInt(request, "z"));
                    if (!level.isInWorldBounds(pos) || !level.isLoaded(pos)) yield failure("not_loaded");
                    var block = level.getBlockEntity(pos);
                    if (block == null) yield failure("block_entity_not_found");
                    yield projection.success(projection.project(block.saveWithFullMetadata(level.registryAccess())));
                }
                default -> throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Unknown read target");
            };
        } catch (BridgeException e) {
            throw e;
        } catch (RuntimeException | StackOverflowError e) {
            // Mod serializers can include private NBT in exception messages.
            return failure("serialization_failed");
        }
    }

    private static Entity findEntity(ServerPlayer player, JsonObject request) {
        if (request.has("entityId") == request.has("entity")) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Specify exactly one of entityId or entity");
        }
        var level = player.level();
        if (request.has("entityId")) return level.getEntity(requiredInt(request, "entityId"));
        Identifier id = Identifier.tryParse(requiredString(request, "entity"));
        if (id == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(id)) return null;
        var type = BuiltInRegistries.ENTITY_TYPE.getValue(id);
        Entity nearest = null;
        double distance = Double.POSITIVE_INFINITY;
        for (Entity candidate : level.getAllEntities()) {
            if (candidate.getType() != type) continue;
            double d = candidate.distanceToSqr(player);
            if (d < distance || (d == distance && nearest != null && candidate.getId() < nearest.getId())) {
                nearest = candidate;
                distance = d;
            }
        }
        return nearest;
    }

    private static Map<String, Object> entityState(Entity entity, NbtProjection projection) {
        var state = new LinkedHashMap<String, Object>();
        state.put("type", EntityType.getKey(entity.getType()).toString());
        state.put("entityId", entity.getId());
        state.put("dimension", entity.level().dimension().identifier().toString());
        state.put("alive", entity.isAlive());
        state.put("x", entity.getX());
        state.put("y", entity.getY());
        state.put("z", entity.getZ());
        if (entity instanceof LivingEntity living) state.put("health", living.getHealth());
        if (entity instanceof ServerPlayer player) {
            state.put("food", player.getFoodData().getFoodLevel());
            state.put("selectedSlot", player.getInventory().getSelectedSlot());
            state.put("gameMode", player.gameMode.getGameModeForPlayer().getSerializedName());
        }
        var output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, entity.registryAccess());
        entity.saveWithoutId(output);
        state.put("nbt", projection.project(output.buildResult()));
        return state;
    }

    private static Map<String, ?> failure(String reason) {
        return Map.of("success", false, "reason", reason);
    }
}
