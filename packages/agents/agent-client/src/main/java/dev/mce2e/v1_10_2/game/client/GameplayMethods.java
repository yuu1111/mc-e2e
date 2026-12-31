package dev.mce2e.v1_10_2.game.client;

import dev.mce2e.shared.EntityNames;

class GameplayMethods {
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
                        state.addProperty("count", stack == null ? 0 : stack.stackSize);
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

    static String itemId(ItemStack stack) {
        return stack == null || stack.stackSize <= 0 ? "minecraft:air" : stack.getItem().getRegistryName().toString();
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
            ItemStack held = player.getMainHandItem();
            if (held == null || !(held.getItem() instanceof BlockItem item)) {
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

    private InteractionResult interactAt(Entity target, Vec3 hit) {
        return mc.playerController.interactWithEntity(player, target, new RayTraceResult(target, hit), player.getMainHandItem(), HAND);
    }

    private InteractionResult useItemOn(BlockHitResult hit) {
        return mc.gameMode.processRightClickBlock(player, level, player.getMainHandItem(), hit.getBlockPos(), hit.sideHit, hit.hitVec, HAND);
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
                used = mc.playerController.interactWithEntity(player, target, player.getMainHandItem(), HAND);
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

    private static String entityType(Entity target) {
        return EntityNames.id(target);
    }
}
