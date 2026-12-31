package dev.mce2e.v26_4_1.server.read;

import static dev.mce2e.server.request.RequestFields.requiredInt;
import static dev.mce2e.server.request.RequestFields.requiredString;

import com.google.gson.JsonObject;
import dev.mce2e.protocol.Inspectable;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.http.BridgeException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.WorldData;

public final class ServerRead {
    private ServerRead() {}

    public static Map<String, ?> read(MinecraftServer server, JsonObject request) {
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        String target = requiredString(request, "target");
        if (target.equals("inspect")) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Unknown read target");
        }
        if (target.equals("player") && request.has("dimension")) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "A player already selects its own dimension");
        }
        ServerPlayer player = request.has("player") ? namedPlayer(players, requiredString(request, "player"))
                : solePlayer(players);
        if (request.has("player") && player == null) {
            return failure("player_not_found");
        }
        ServerLevel level = request.has("dimension") ? dimension(server, requiredString(request, "dimension"))
                : player == null ? server.overworld() : player.level();
        if (level == null) {
            return failure("dimension_not_found");
        }
        return query(level, player, target, request);
    }

    public static Map<String, ?> inspect(MinecraftServer server, JsonObject request) {
        ServerPlayer player = solePlayer(server.getPlayerList().getPlayers());
        return query(player == null ? server.overworld() : player.level(), player, "inspect", request);
    }

    private static Map<String, ?> query(ServerLevel level, ServerPlayer player, String target, JsonObject request) {
        NbtProjection projection = new NbtProjection(request);
        MinecraftServer server = level.getServer();
        try {
            return switch (target) {
                case "world" -> {
                    WorldData data = server.getWorldData();
                    CompoundTag tag = data.createTag(data.getSinglePlayerUUID());
                    yield projection.success(Map.of(
                            "dimension", level.dimension().identifier().toString(),
                            "difficulty", data.getDifficulty().getSerializedName(),
                            "tickFrozen", server.tickRateManager().isFrozen(),
                            "gameTime", level.getGameTime(),
                            "dayTime", level.getOverworldClockTime(),
                            "nbt", projection.project(tag)));
                }
                case "player" -> player == null ? failure("single_player_required")
                        : projection.success(entityState(player, projection));
                case "entity" -> entity(level, player, request, projection);
                case "gametest" -> GameTestRead.list(server, projection);
                case "recipe" -> RecipeRead.query(level, request, projection);
                case "blockEntity", "inspect" -> {
                    BlockPos pos = new BlockPos(requiredInt(request, "x"), requiredInt(request, "y"), requiredInt(request, "z"));
                    if (!level.isInWorldBounds(pos) || !level.isLoaded(pos)) {
                        yield failure("not_loaded");
                    }
                    BlockEntity block = level.getBlockEntity(pos);
                    boolean inspect = target.equals("inspect");
                    if (block == null) {
                        yield failure(inspect ? "not_inspectable" : "block_entity_not_found");
                    }
                    if (inspect && block instanceof Inspectable machine) {
                        yield Map.of("success", true, "source", "explicit", "state", Map.copyOf(machine.inspectState()));
                    }
                    CompoundTag tag = block.saveWithFullMetadata(level.registryAccess());
                    yield inspect ? projection.inspection(tag) : projection.success(projection.project(tag));
                }
                default -> throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Unknown read target");
            };
        } catch (BridgeException e) {
            throw e;
        } catch (RuntimeException | StackOverflowError e) {
            return failure("serialization_failed");
        }
    }

    static <T> T solePlayer(List<T> players) {
        return players.size() == 1 ? players.getFirst() : null;
    }

    private static ServerPlayer namedPlayer(List<ServerPlayer> players, String selector) {
        for (ServerPlayer p : players) {
            if (selector.equalsIgnoreCase(p.getGameProfile().name()) || selector.equalsIgnoreCase(p.getUUID().toString())) {
                return p;
            }
        }
        return null;
    }

    private static ServerLevel dimension(MinecraftServer server, String value) {
        Identifier id = Identifier.tryParse(value);
        for (ServerLevel level : server.getAllLevels()) {
            if (level.dimension().identifier().equals(id)) {
                return level;
            }
        }
        return null;
    }

    private static Map<String, ?> entity(ServerLevel level, ServerPlayer player, JsonObject request, NbtProjection projection) {
        if (request.has("entityId") == request.has("entity")) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Specify exactly one of entityId or entity");
        }
        if (request.has("entityId")) {
            Entity entity = level.getEntity(requiredInt(request, "entityId"));
            return entity == null ? failure("entity_not_found") : projection.success(entityState(entity, projection));
        }
        Identifier id = Identifier.tryParse(requiredString(request, "entity"));
        if (id == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(id)) {
            return failure("entity_not_found");
        }
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(id);
        Entity nearest = null;
        double distance = Double.POSITIVE_INFINITY;
        boolean hasOrigin = player != null && player.level() == level;
        for (Entity candidate : level.getAllEntities()) {
            if (candidate.getType() != type) {
                continue;
            }
            if (!hasOrigin && nearest != null) {
                return failure("ambiguous_entity");
            }
            double d = hasOrigin ? candidate.distanceToSqr(player) : 0;
            if (d < distance || (d == distance && nearest != null && candidate.getId() < nearest.getId())) {
                nearest = candidate;
                distance = d;
            }
        }
        return nearest == null ? failure("entity_not_found") : projection.success(entityState(nearest, projection));
    }

    private static Map<String, Object> entityState(Entity entity, NbtProjection projection) {
        LinkedHashMap<String, Object> state = new LinkedHashMap<String, Object>();
        state.put("type", EntityType.getKey(entity.getType()).toString());
        state.put("entityId", entity.getId());
        state.put("dimension", entity.level().dimension().identifier().toString());
        state.put("alive", entity.isAlive());
        state.put("x", entity.getX());
        state.put("y", entity.getY());
        state.put("z", entity.getZ());
        if (entity instanceof LivingEntity living) {
            state.put("health", living.getHealth());
        }
        if (entity instanceof ServerPlayer player) {
            state.put("food", player.getFoodData().getFoodLevel());
            state.put("selectedSlot", player.getInventory().getSelectedSlot());
            state.put("gameMode", player.gameMode.getGameModeForPlayer().getSerializedName());
        }
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, entity.registryAccess());
        entity.saveWithoutId(output);
        state.put("nbt", projection.project(output.buildResult()));
        return state;
    }

    private static Map<String, ?> failure(String reason) {
        return Map.of("success", false, "reason", reason);
    }
}
