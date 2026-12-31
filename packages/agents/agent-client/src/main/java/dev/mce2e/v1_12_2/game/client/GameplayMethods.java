package dev.mce2e.v1_12_2.game.client;

import net.minecraft.entity.EntityList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.RayTraceResult;

class GameplayMethods {
    static String itemId(ItemStack stack) {
        return stack.getItem().getRegistryName().toString();
    }

    private static String blockId(BlockState state) {
        return state.getBlock().getRegistryName().toString();
    }

    private static String placementId(BlockItem item) {
        return item.getBlock().getRegistryName().toString();
    }

    private static String entityType(Entity target) {
        ResourceLocation name = EntityList.getKey(target);
        return name == null && target instanceof EntityPlayer ? "minecraft:player" : String.valueOf(name);
    }

    private boolean air(BlockState state, BlockPos pos) {
        return state.getBlock().isAir(state, level, pos);
    }

    private Vec3 shapeCenter(BlockState clicked, BlockPos support) {
        AABB box = clicked.getBoundingBox(level, support);
        if (box == null || box.getAverageEdgeLength() <= 0) {
            throw new IllegalArgumentException("empty_shape");
        }
        return box.getCenter().add(support.getX(), support.getY(), support.getZ());
    }

    private static Iterable<Property<?>> properties(BlockState state) {
        return state.getPropertyKeys();
    }

    private static <T extends Comparable<T>> String value(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }

    private BlockHitResult traceBlock(Vec3 aim, BlockPos support) {
        BlockHitResult hit = level.rayTraceBlocks(eyePosition(), aim, false);
        if (hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK || !hit.getBlockPos().equals(support)) {
            throw new IllegalArgumentException("block_not_visible");
        }
        return hit;
    }

    private InteractionResult interactAt(Entity target, Vec3 hit) {
        return mc.playerController.interactWithEntity(player, target, new RayTraceResult(target, hit), HAND);
    }

    static void setDown(KeyMapping key, boolean down) {
        KeyMapping.setKeyBindState(key.getKeyCode(), down);
    }

    private static boolean removed(Entity target) {
        return target.isDead;
    }
}
