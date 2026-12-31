package dev.mce2e.game.client.v1_21_1_game;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.execution.MainThreadExecutor;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.IntFunction;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class Gameplay {
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;
    private static Gameplay active;

    private final Minecraft mc;
    private final LocalPlayer player;
    private final ClientLevel level;
    private final JsonObject body;
    private final CompletableFuture<JsonObject> result;
    private IntFunction<JsonObject> check;
    private KeyMapping held;
    private boolean mining;
    private int ticks;

    public static boolean mining() {
        return active != null && active.mining;
    }

    private Gameplay(Minecraft mc, JsonObject body, CompletableFuture<JsonObject> result) {
        this.result = result;
        this.mc = mc;
        player = mc.player;
        level = mc.level;
        this.body = body;
    }

    static JsonObject observe(JsonObject body) {
        Minecraft mc = Minecraft.getInstance();
        return new MainThreadExecutor(mc::execute, Protocol.CLIENT_TIMEOUT_MS).call(() -> {
            if (mc.player == null || mc.level == null) {
                return failure("not_in_world");
            }
            Gameplay game = new Gameplay(mc, body, new CompletableFuture<>());
            try {
                return switch (game.text("target")) {
                    case "block" -> game.blockState(game.position());
                    case "hand" -> {
                        ItemStack stack = mc.player.getMainHandItem();
                        JsonObject state = response(true, "");
                        state.addProperty("item", itemId(stack));
                        state.addProperty("count", stack.getCount());
                        yield state;
                    }
                    case "entity" -> entityState(game.entity());
                    default -> failure("invalid_target");
                };
            } catch (IllegalArgumentException e) {
                return failure(e.getMessage());
            }
        });
    }

    static boolean busy() {
        return active != null;
    }

    static JsonObject execute(JsonObject body) {
        long timeout = GameInput.timeoutMs(body);
        Minecraft mc = Minecraft.getInstance();
        CompletableFuture<JsonObject> reply = new CompletableFuture<>();
        mc.execute(() -> {
            if (reply.isDone()) {
                return;
            }
            if (active != null || GameInput.busy() || Navigation.busy()) {
                reply.complete(failure("gameplay_busy"));
                return;
            }
            Gameplay game = new Gameplay(mc, body, reply);
            try {
                if (mc.player == null || mc.level == null || mc.gameMode == null) {
                    reply.complete(failure("not_in_world"));
                } else if (mc.screen != null) {
                    reply.complete(failure("screen_open"));
                } else if (mc.isPaused() || !mc.player.isAlive() || mc.player.isSpectator()) {
                    reply.complete(failure("player_unavailable"));
                } else {
                    game.start();
                    if (game.check != null) {
                        active = game;
                    }
                }
            } catch (IllegalArgumentException e) {
                game.finish(failure(e.getMessage()));
            } catch (RuntimeException e) {
                game.abort(e);
            }
        });
        try {
            return reply.get(timeout, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            return failure("gameplay_timeout");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return failure("interrupted");
        } catch (ExecutionException e) {
            throw new IllegalStateException(e.getCause());
        } finally {
            if (reply.cancel(false)) {
                mc.execute(() -> {
                    if (active != null && active.result == reply) {
                        active.finish(failure("cancelled"));
                    }
                });
            }
        }
    }

    static void tick(Minecraft mc) {
        Gameplay game = active;
        if (game == null) {
            return;
        }
        try {
            if (game.player != mc.player || game.level != mc.level || !game.player.isAlive()) {
                game.finish(failure("world_or_player_changed"));
            } else if ((game.held != null || game.mining) && (mc.screen != null || mc.isPaused())) {
                game.finish(failure(game.mining ? "mining_interrupted" : "movement_interrupted"));
            } else {
                JsonObject response = game.check.apply(++game.ticks);
                if (response != null) {
                    game.finish(response);
                }
            }
        } catch (IllegalArgumentException e) {
            game.finish(failure(e.getMessage()));
        } catch (RuntimeException e) {
            game.abort(e);
        }
    }

    private void release() {
        if (held != null) {
            setDown(held, false);
        }
        if (mining && mc.gameMode != null && mc.level == level) {
            mc.gameMode.stopDestroyBlock();
        }
        if (active == this) {
            active = null;
        }
    }

    private void finish(JsonObject response) {
        release();
        result.complete(response);
    }

    private void abort(RuntimeException error) {
        release();
        result.completeExceptionally(error);
    }

    static void setDown(KeyMapping key, boolean down) {
        key.setDown(down);
    }

    private static boolean consumesAction(InteractionResult result) {
        return result.consumesAction();
    }

    static float yaw(LocalPlayer player) {
        return player.getYRot();
    }

    static float pitch(LocalPlayer player) {
        return player.getXRot();
    }

    static void rotate(LocalPlayer player, float yaw, float pitch) {
        player.setYRot(yaw);
        player.setXRot(pitch);
    }

    private Vec3 eyePosition() {
        return player.getEyePosition();
    }

    private static boolean removed(Entity target) {
        return target.isRemoved();
    }

    private void start() {
        switch (text("action")) {
            case "look" -> {
                float yaw = (float) number("yaw");
                float pitch = (float) number("pitch");
                if (!Float.isFinite(yaw) || pitch < -90 || pitch > 90) {
                    throw invalid("rotation");
                }
                rotate(player, yaw, pitch);
                JsonObject state = response(yaw(player) == yaw && pitch(player) == pitch, "rotation_mismatch");
                state.addProperty("yaw", yaw(player));
                state.addProperty("pitch", pitch(player));
                finish(state);
            }
            case "move" -> move();
            case "interact" -> {
                switch (text("target")) {
                    case "entity" -> useEntity(false);
                    case "block" -> useBlock("interact");
                    default -> throw invalid("target");
                }
            }
            case "place", "dig" -> useBlock(text("action"));
            case "attack" -> useEntity(true);
            default -> throw invalid("action");
        }
    }

    private void move() {
        double distance = body.has("distance") ? number("distance") : 0;
        if (body.has("distance") ? distance <= 0 : !body.has("ticks")) {
            throw invalid("distance");
        }
        int limit = body.has("ticks") ? integer("ticks")
                : Math.max(60, (int) Math.min(Math.ceil(distance * 6), GameInput.MAX_TICKS));
        if (limit < 1 || limit > GameInput.MAX_TICKS) {
            throw invalid("ticks");
        }
        String direction = text("direction");
        float offset = switch (direction) {
            case "forward" -> 0;
            case "back" -> 180;
            case "left" -> -90;
            case "right" -> 90;
            default -> throw invalid("direction");
        };
        KeyMapping key = switch (direction) {
            case "forward" -> mc.options.keyUp;
            case "back" -> mc.options.keyDown;
            case "left" -> mc.options.keyLeft;
            default -> mc.options.keyRight;
        };
        if (key.isDown()) {
            throw new IllegalArgumentException("key_already_down");
        }
        Vec3 start = player.position();
        Vec3 axis = Vec3.directionFromRotation(0, yaw(player) + offset);
        held = key;
        setDown(held, true);
        check = elapsed -> {
            double moved = player.position().subtract(start).dot(axis);
            boolean reached = distance > 0 ? moved >= distance : elapsed == limit && moved > 1.0e-5;
            if (!reached && elapsed < limit) {
                return null;
            }
            JsonObject state = response(reached, "distance_not_reached");
            coordinates(state, player.position());
            state.addProperty("distance", moved);
            state.addProperty("ticks", elapsed);
            return state;
        };
    }

    private static Vec3 faceCenter(BlockPos support, Direction face) {
        return Vec3.atCenterOf(support).add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.499));
    }

    private static boolean sameBlock(BlockState current, BlockState before) {
        return current.is(before.getBlock());
    }

    private static boolean died(LivingEntity living) {
        return living.isDeadOrDying();
    }

    private BlockHitResult traceBlock(Vec3 aim, BlockPos support) {
        BlockHitResult hit = level.clip(new ClipContext(eyePosition(), aim,
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        if (hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(support)) {
            throw new IllegalArgumentException("block_not_visible");
        }
        return hit;
    }

    private static Direction hitFace(BlockHitResult hit) {
        return hit.getDirection();
    }

    static String itemId(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    private static String placementId(BlockItem item) {
        return BuiltInRegistries.BLOCK.getKey(item.getBlock()).toString();
    }

    private boolean air(BlockState state, BlockPos pos) {
        return state.isAir();
    }

    private Vec3 shapeCenter(BlockState clicked, BlockPos support) {
        VoxelShape shape = clicked.getShape(level, support);
        if (shape.isEmpty()) {
            throw new IllegalArgumentException("empty_shape");
        }
        return shape.bounds().getCenter().add(support.getX(), support.getY(), support.getZ());
    }

    private InteractionResult interactAt(Entity target, Vec3 hit) {
        return mc.gameMode.interactAt(player, target, new EntityHitResult(target, hit), HAND);
    }

    private static Iterable<Property<?>> properties(BlockState state) {
        return state.getProperties();
    }

    private void useBlock(String action) {
        BlockPos pos = position();
        boolean place = action.equals("place");
        Direction face = body.has("face") ? Direction.byName(text("face")) : Direction.UP;
        if (face == null) {
            throw invalid("face");
        }
        BlockPos support = place ? pos.relative(face.getOpposite()) : pos;
        requireLoaded(support);
        BlockState before = level.getBlockState(pos);
        BlockState clicked = level.getBlockState(support);
        if (air(clicked, support)) {
            throw new IllegalArgumentException("missing_block");
        }
        if (!inReach(support)) {
            throw new IllegalArgumentException("out_of_reach");
        }
        Vec3 center = shapeCenter(clicked, support);
        Vec3 aim = place ? faceCenter(support, face) : center;
        BlockHitResult hit = traceBlock(aim, support);
        if ((place || body.has("face")) && face != hitFace(hit)) {
            throw new IllegalArgumentException("face_not_visible");
        }
        if (action.equals("dig")) {
            if (!player.isCreative() && before.getDestroyProgress(player, level, pos) <= 0) {
                throw new IllegalArgumentException("unbreakable_block");
            }
            if (!mc.gameMode.startDestroyBlock(pos, hitFace(hit))) {
                throw new IllegalArgumentException("dig_rejected");
            }
            swing();
            if (!mc.gameMode.isDestroying()) {
                confirmBlock(pos, null);
                return;
            }
            mining = true;
            check = elapsed -> {
                requireLoaded(pos);
                if (!inReach(pos)) {
                    return failure("out_of_reach");
                }
                if (air(level.getBlockState(pos), pos)) {
                    mining = false;
                    confirmBlock(pos, null);
                    ticks = 0;
                    return null;
                }
                if (elapsed > GameInput.MAX_TICKS) {
                    return failure("mining_timeout");
                }
                if (!sameBlock(level.getBlockState(pos), before) || !mc.gameMode.isDestroying()
                        || !mc.gameMode.continueDestroyBlock(pos, hitFace(hit))) {
                    return failure("mining_interrupted");
                }
                swing();
                return null;
            };
            return;
        }
        String expected = null;
        if (place) {
            if (!air(before, pos) || replaceable(clicked)) {
                throw new IllegalArgumentException("invalid_placement_site");
            }
            if (!(player.getMainHandItem().getItem() instanceof BlockItem item)) {
                throw new IllegalArgumentException("no_block_in_main_hand");
            }
            expected = placementId(item);
            if (body.has("block") && !text("block").equals(expected)) {
                throw new IllegalArgumentException("wrong_held_block");
            }
        }
        InteractionResult used = useItemOn(hit);
        if (!consumesAction(used)) {
            throw new IllegalArgumentException("block_interaction_rejected");
        }
        swing();
        if (place) {
            confirmBlock(pos, expected);
        } else {
            check = elapsed -> elapsed >= 3 ? blockState(pos) : null;
        }
    }

    private InteractionResult useItemOn(BlockHitResult hit) {
        return mc.gameMode.useItemOn(player, HAND, hit);
    }

    private void confirmBlock(BlockPos pos, String expected) {
        check = elapsed -> {
            if (elapsed < 3) {
                return null;
            }
            requireLoaded(pos);
            BlockState state = level.getBlockState(pos);
            boolean matches = expected == null ? air(state, pos) : expected.equals(blockId(state));
            if (!matches && elapsed < 20) {
                return null;
            }
            JsonObject observed = blockState(pos);
            if (!matches) {
                observed.addProperty("success", false);
                observed.addProperty("reason", "block_state_mismatch");
            }
            return observed;
        };
    }

    private static boolean spectator(Entity target) {
        return target.isSpectator();
    }

    private Vec3 entityHit(Entity target) {
        return target.getBoundingBox().clip(eyePosition(), target.getBoundingBox().getCenter())
                .orElse(target.getBoundingBox().getCenter());
    }

    private void useEntity(boolean attack) {
        Entity target = entity();
        if (!target.isAlive() || spectator(target) || !target.isPickable()) {
            throw new IllegalArgumentException("invalid_entity_target");
        }
        boolean inRange = entityInReach(target, attack);
        if (!inRange) {
            throw new IllegalArgumentException("out_of_reach");
        }
        if (!player.hasLineOfSight(target)) {
            throw new IllegalArgumentException("entity_not_visible");
        }
        if (!attack) {
            Vec3 hit = entityHit(target);
            InteractionResult used = interactAt(target, hit);
            if (!consumesAction(used)) {
                used = mc.gameMode.interact(player, target, HAND);
            }
            if (!consumesAction(used)) {
                throw new IllegalArgumentException("entity_interaction_rejected");
            }
            swing();
            check = elapsed -> elapsed >= 3 ? entityState(target) : null;
            return;
        }
        if (!(target instanceof LivingEntity living) || !target.isAttackable()) {
            throw new IllegalArgumentException("not_attackable");
        }
        float health = living.getHealth();
        mc.gameMode.attack(player, target);
        swing();
        check = elapsed -> {
            boolean damaged = living.getHealth() < health || died(living);
            if (!damaged && elapsed < 30 && !removed(living)) {
                return null;
            }
            JsonObject state = entityState(living);
            state.addProperty("healthBefore", health);
            if (!damaged) {
                state.addProperty("success", false);
                state.addProperty("reason", "no_damage_observed");
            }
            return state;
        };
    }

    private void swing() {
        player.swing(HAND);
    }

    private Iterable<Entity> entities() {
        return level.entitiesForRendering();
    }

    private Entity entity() {
        String type = body.has("entity") ? text("entity") : null;
        if (body.has("entityId")) {
            Entity target = level.getEntity(integer("entityId"));
            if (target != null && target != player && (type == null || type.equals(entityType(target)))) {
                return target;
            }
        } else {
            if (type == null) {
                throw invalid("entity");
            }
            Entity nearest = null;
            for (Entity candidate : entities()) {
                if (candidate == player || !candidate.isAlive() || !type.equals(entityType(candidate))) {
                    continue;
                }
                if (nearest == null || player.distanceToSqr(candidate) < player.distanceToSqr(nearest)) {
                    nearest = candidate;
                }
            }
            if (nearest != null) {
                return nearest;
            }
        }
        throw new IllegalArgumentException("entity_not_found");
    }

    private static String entityType(Entity target) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).toString();
    }

    private static Vec3 packetCoordinates(Entity target) {
        return target.getPositionCodec().decode(0, 0, 0);
    }

    private static JsonObject entityState(Entity target) {
        JsonObject state = response(true, "");
        coordinates(state, target.position());
        JsonObject received = new JsonObject();
        coordinates(received, packetCoordinates(target));
        state.add("packetPosition", received);
        state.addProperty("tickCount", target.tickCount);
        state.addProperty("entity", entityType(target));
        state.addProperty("entityId", target.getId());
        state.addProperty("alive", target.isAlive());
        if (target instanceof LivingEntity living) {
            state.addProperty("health", living.getHealth());
        }
        return state;
    }

    private BlockPos position() {
        BlockPos pos = new BlockPos(integer("x"), integer("y"), integer("z"));
        requireLoaded(pos);
        return pos;
    }

    private void requireLoaded(BlockPos pos) {
        if (!level.isInWorldBounds(pos) || !level.hasChunkAt(pos)) {
            throw new IllegalArgumentException("block_not_loaded");
        }
    }

    private static String blockId(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
    }

    private JsonObject blockState(BlockPos pos) {
        requireLoaded(pos);
        BlockState state = level.getBlockState(pos);
        JsonObject observed = response(true, "");
        observed.addProperty("x", pos.getX());
        observed.addProperty("y", pos.getY());
        observed.addProperty("z", pos.getZ());
        observed.addProperty("block", blockId(state));
        JsonObject properties = new JsonObject();
        for (Property<?> property : properties(state)) {
            properties.addProperty(property.getName(), value(state, property));
        }
        observed.add("properties", properties);
        return observed;
    }

    private static <T extends Comparable<T>> String value(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }

    private static void coordinates(JsonObject state, Vec3 pos) {
        state.addProperty("x", pos.x);
        state.addProperty("y", pos.y);
        state.addProperty("z", pos.z);
    }

    private String text(String key) {
        if (body.get(key) instanceof JsonPrimitive p && p.isString() && !p.getAsString().isBlank()) {
            return p.getAsString();
        }
        throw invalid(key);
    }

    private double number(String key) {
        if (body.get(key) instanceof JsonPrimitive p && p.isNumber() && Double.isFinite(p.getAsDouble())) {
            return p.getAsDouble();
        }
        throw invalid(key);
    }

    private int integer(String key) {
        double n = number(key);
        if (n != (int) n) {
            throw invalid(key);
        }
        return (int) n;
    }

    private static IllegalArgumentException invalid(String key) {
        return new IllegalArgumentException("invalid_" + key);
    }

    private static JsonObject failure(String reason) {
        return response(false, reason);
    }

    private static JsonObject response(boolean success, String reason) {
        JsonObject result = new JsonObject();
        result.addProperty("success", success);
        result.addProperty("reason", success ? "ok" : reason);
        return result;
    }

    private boolean inReach(BlockPos pos) {
        return player.canInteractWithBlock(pos, 0);
    }

    private boolean entityInReach(Entity target, boolean attack) {
        return attack ? player.canInteractWithEntity(target.getBoundingBox(), 0)
                : player.canInteractWithEntity(target, 0);
    }

    private static boolean replaceable(BlockState state) {
        return state.canBeReplaced();
    }
}
