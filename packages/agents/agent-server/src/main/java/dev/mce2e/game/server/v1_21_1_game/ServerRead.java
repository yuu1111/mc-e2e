package dev.mce2e.game.server.v1_21_1_game;

import static dev.mce2e.game.server.ServerBridge.requiredInt;
import static dev.mce2e.game.server.ServerBridge.requiredString;

import com.google.gson.JsonObject;
import dev.mce2e.protocol.Inspectable;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.http.BridgeException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.WorldData;
import net.minecraft.world.phys.Vec3;

final class ServerRead {
    private ServerRead() {}

    static Map<String, ?> read(MinecraftServer server, JsonObject request) {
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
                : player == null ? ServerBridge.overworld(server) : player.serverLevel();
        if (level == null) {
            return failure("dimension_not_found");
        }
        return query(level, player, target, request);
    }

    static Map<String, ?> inspect(MinecraftServer server, JsonObject request) {
        ServerPlayer player = solePlayer(server.getPlayerList().getPlayers());
        return query(player == null ? ServerBridge.overworld(server) : player.serverLevel(), player, "inspect", request);
    }

    private static Map<String, ?> query(ServerLevel level, ServerPlayer player, String target, JsonObject request) {
        NbtProjection projection = new NbtProjection(request);
        MinecraftServer server = level.getServer();
        try {
            return switch (target) {
                case "world" -> world(level, projection);
                case "player" -> player == null ? failure("single_player_required")
                        : projection.success(entityState(player, projection));
                case "entity" -> entity(level, player, request, projection);
                case "gametest" -> gameTests(server, projection);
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
                    CompoundTag tag = saveBlock(block, level);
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

    private static Map<String, ?> world(ServerLevel level, NbtProjection projection) {
        MinecraftServer server = level.getServer();
        WorldData data = server.getWorldData();
        CompoundTag tag = data.createTag(server.registryAccess(), data.getLoadedPlayerTag());
        return projection.success(Map.of(
                "dimension", ServerBridge.dimensionId(level).toString(),
                "difficulty", data.getDifficulty().getKey(),
                "tickFrozen", ServerBridge.frozen(server),
                "gameTime", level.getGameTime(),
                "dayTime", level.getDayTime(),
                "nbt", projection.project(tag)));
    }

    private static Iterable<Entity> entities(ServerLevel level, ResourceLocation id) {
        return level.getAllEntities();
    }

    private static Map<String, ?> gameTests(MinecraftServer server, NbtProjection projection) {
        return GameTestRead.list(server, projection);
    }

    static <T> T solePlayer(List<T> players) {
        return players.size() == 1 ? players.get(0) : null;
    }

    private static ServerPlayer namedPlayer(List<ServerPlayer> players, String selector) {
        for (ServerPlayer p : players) {
            if (selector.equalsIgnoreCase(p.getGameProfile().getName()) || selector.equalsIgnoreCase(p.getUUID().toString())) {
                return p;
            }
        }
        return null;
    }

    private static ServerLevel dimension(MinecraftServer server, String value) {
        ResourceLocation id = ServerBridge.parseKey(value);
        for (ServerLevel level : ServerBridge.levels(server)) {
            if (ServerBridge.dimensionId(level).equals(id)) {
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
        ResourceLocation id = ServerBridge.parseKey(requiredString(request, "entity"));
        if (id == null || !registered(id)) {
            return failure("entity_not_found");
        }
        Entity nearest = null;
        double distance = Double.POSITIVE_INFINITY;
        boolean hasOrigin = player != null && player.serverLevel() == level;
        for (Entity candidate : entities(level, id)) {
            if (!matches(candidate, id)) {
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
        state.put("type", entityName(entity));
        state.put("entityId", entity.getId());
        state.put("dimension", ServerBridge.dimensionId(entity.getCommandSenderWorld()).toString());
        state.put("alive", entity.isAlive());
        Vec3 coordinates = entity.position();
        state.put("x", coordinates.x);
        state.put("y", coordinates.y);
        state.put("z", coordinates.z);
        if (entity instanceof LivingEntity living) {
            state.put("health", living.getHealth());
        }
        if (entity instanceof ServerPlayer player) {
            state.put("food", player.getFoodData().getFoodLevel());
            state.put("selectedSlot", ServerBridge.inventory(player).selected);
            state.put("gameMode", player.gameMode.getGameModeForPlayer().getName());
        }
        state.put("nbt", projection.project(entity.saveWithoutId(new CompoundTag())));
        return state;
    }

    private static Map<String, ?> failure(String reason) {
        return Map.of("success", false, "reason", reason);
    }

    private static CompoundTag saveBlock(BlockEntity block, ServerLevel level) {
        return block.saveWithFullMetadata(level.registryAccess());
    }

    static String entityName(Entity entity) {
        return EntityType.getKey(entity.getType()).toString();
    }

    private static boolean registered(ResourceLocation id) {
        return BuiltInRegistries.ENTITY_TYPE.containsKey(id);
    }

    private static boolean matches(Entity entity, ResourceLocation id) {
        return entity.getType() == BuiltInRegistries.ENTITY_TYPE.get(id);
    }
}
