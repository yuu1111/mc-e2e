package dev.mce2e.game.client.v1_21_1_game;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

final class Navigation {
    private static final int MAX_VISITED = 4096;
    private static Navigation active;

    private final Minecraft mc;
    private final LocalPlayer player;
    private final ClientLevel level;
    private final BlockPos goal;
    private final long deadline;
    private final CompletableFuture<JsonObject> reply;
    private final ArrayDeque<BlockPos> route = new ArrayDeque<>();
    private int stepTicks;

    private Navigation(Minecraft mc, BlockPos goal, long deadline, CompletableFuture<JsonObject> reply) {
        this.mc = mc;
        this.player = mc.player;
        this.level = mc.level;
        this.goal = goal;
        this.deadline = deadline;
        this.reply = reply;
    }

    static boolean busy() {
        return active != null;
    }

    static JsonObject go(JsonObject body) {
        BlockPos goal;
        int timeout;
        try {
            goal = new BlockPos(integer(body, "x"), integer(body, "y"), integer(body, "z"));
            timeout = body.has("timeoutMs") ? integer(body, "timeoutMs") : 15_000;
            if (timeout < 1 || timeout > 120_000) {
                return response(null, "invalid_timeoutMs");
            }
        } catch (IllegalArgumentException e) {
            return response(null, e.getMessage());
        }

        Minecraft mc = Minecraft.getInstance();
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeout);
        CompletableFuture<JsonObject> reply = new CompletableFuture<>();
        mc.execute(() -> {
            if (reply.isDone()) {
                return;
            }
            if (busy() || Gameplay.busy() || GameInput.busy()) {
                reply.complete(response(mc.player, "gameplay_busy"));
            } else if (mc.player == null || mc.level == null) {
                reply.complete(response(null, "not_in_world"));
            } else if (mc.screen != null) {
                reply.complete(response(mc.player, "screen_open"));
            } else if (mc.options.keyUp.isDown() || mc.options.keyJump.isDown() || mc.options.keyDown.isDown()
                    || mc.options.keyLeft.isDown() || mc.options.keyRight.isDown()) {
                reply.complete(response(mc.player, "key_already_down"));
            } else {
                active = new Navigation(mc, goal, deadline, reply);
            }
        });
        try {
            return reply.get(timeout + 500L, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            return response(null, "timeout");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return response(null, "interrupted");
        } catch (ExecutionException e) {
            throw new IllegalStateException(e.getCause());
        } finally {
            if (reply.cancel(false)) {
                mc.execute(() -> {
                    if (active != null && active.reply == reply) {
                        active.release();
                    }
                });
            }
        }
    }

    static void tick(Minecraft mc) {
        Navigation nav = active;
        if (nav == null) {
            return;
        }
        try {
            if (nav.player != mc.player || nav.level != mc.level) {
                nav.finish("world_or_player_changed");
            } else if (mc.screen != null) {
                nav.finish("screen_open");
            } else if (mc.isPaused() || !nav.player.isAlive() || nav.player.isSpectator()) {
                nav.finish("player_unavailable");
            } else if (nav.expired()) {
                nav.finish("timeout");
            } else {
                nav.walk();
            }
        } catch (RuntimeException e) {
            nav.release();
            nav.reply.completeExceptionally(e);
        }
    }

    private boolean expired() {
        return reply.isCancelled() || System.nanoTime() - deadline >= 0;
    }

    private static boolean stopped(LocalPlayer player) {
        return player.getDeltaMovement().horizontalDistanceSqr() < 0.001;
    }

    private boolean grounded() {
        return player.onGround();
    }

    private BlockPos startPosition() {
        return player.blockPosition();
    }

    private void walk() {
        if (route.isEmpty()) {
            if (!grounded()) {
                return;
            }
            if (!plan(startPosition())) {
                finish(expired() ? "timeout" : "unreachable");
                return;
            }
        }
        BlockPos next = route.getFirst();
        double dx = next.getX() + 0.5 - player.position().x;
        double dz = next.getZ() + 0.5 - player.position().z;
        double distance = Math.hypot(dx, dz);
        boolean grounded = grounded();
        boolean arrived = grounded && distance < 0.25 && Math.abs(player.position().y - next.getY()) < 0.05;
        if (arrived) {
            Gameplay.setDown(mc.options.keyJump, false);
            Gameplay.setDown(mc.options.keyUp, false);
            if (next.equals(goal)) {
                if (stopped(player)) {
                    finish("ok");
                }
                return;
            }
            route.removeFirst();
            stepTicks = 0;
            walk();
            return;
        }
        if (++stepTicks > 40) {
            finish("unreachable");
            return;
        }
        Gameplay.rotate(player, (float) Math.toDegrees(Math.atan2(-dx, dz)), 0);
        Gameplay.setDown(mc.options.keyJump, grounded && next.getY() - player.position().y > 0.5);
        Gameplay.setDown(mc.options.keyUp, grounded || distance > 0.35);
    }

    private record Node(BlockPos pos, Node parent, int cost, int remaining) {
        int score() {
            return cost + remaining;
        }
    }

    private int estimate(BlockPos pos) {
        return Math.abs(goal.getX() - pos.getX()) + Math.abs(goal.getZ() - pos.getZ());
    }

    private boolean plan(BlockPos start) {
        if (!standable(goal)) {
            return false;
        }
        PriorityQueue<Node> open = new PriorityQueue<>(Comparator.comparingInt(Node::score)
                .thenComparingInt(Node::remaining));
        Map<BlockPos, Integer> costs = new HashMap<>();
        Map<BlockPos, Boolean> floors = new HashMap<>();
        open.add(new Node(start, null, 0, estimate(start)));
        costs.put(start, 0);
        while (!open.isEmpty() && costs.size() <= MAX_VISITED && !expired()) {
            Node node = open.remove();
            BlockPos pos = node.pos();
            if (node.cost() != costs.get(pos)) {
                continue;
            }
            if (pos.equals(goal)) {
                for (Node n = node; n != null; n = n.parent()) {
                    route.addFirst(n.pos());
                }
                return true;
            }
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                BlockPos side = pos.relative(dir);
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos next = side.above(dy);
                    int cost = node.cost() + 1 + Math.abs(dy);
                    if (costs.size() >= MAX_VISITED && !costs.containsKey(next)) {
                        continue;
                    }
                    if (cost >= costs.getOrDefault(next, Integer.MAX_VALUE)) {
                        continue;
                    }
                    if (!floors.computeIfAbsent(next, this::standable)) {
                        continue;
                    }
                    if (dy > 0 && (!clear(pos, 3.1) || !clear(next, 2.1))) {
                        continue;
                    }
                    if (dy < 0 && !clear(next, 2.8)) {
                        continue;
                    }
                    costs.put(next, cost);
                    open.add(new Node(next, node, cost, estimate(next)));
                }
            }
        }
        return false;
    }

    private boolean standable(BlockPos pos) {
        if (!level.isInWorldBounds(pos) || !level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos)) {
            return false;
        }
        BlockPos below = pos.below();
        return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)
                && level.getFluidState(pos).isEmpty() && clear(pos, 1.8);
    }

    private boolean clear(BlockPos pos, double height) {
        double x = pos.getX(), y = pos.getY(), z = pos.getZ();
        return level.noCollision(player, new AABB(x + 0.2, y, z + 0.2, x + 0.8, y + height, z + 0.8));
    }

    private void release() {
        Gameplay.setDown(mc.options.keyUp, false);
        Gameplay.setDown(mc.options.keyJump, false);
        active = null;
    }

    private void finish(String reason) {
        release();
        reply.complete(response(player, reason));
    }

    private static int integer(JsonObject body, String key) {
        if (body.get(key) instanceof JsonPrimitive p && p.isNumber() && p.getAsDouble() == p.getAsInt()) {
            return p.getAsInt();
        }
        throw new IllegalArgumentException("invalid_" + key);
    }

    private static JsonObject response(LocalPlayer player, String reason) {
        JsonObject result = new JsonObject();
        result.addProperty("success", reason.equals("ok"));
        result.addProperty("reason", reason);
        if (player != null) {
            result.addProperty("x", player.position().x);
            result.addProperty("y", player.position().y);
            result.addProperty("z", player.position().z);
        }
        return result;
    }
}
