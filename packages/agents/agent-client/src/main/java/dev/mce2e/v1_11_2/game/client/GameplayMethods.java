package dev.mce2e.v1_11_2.game.client;

class GameplayMethods {
    private Vec3 shapeCenter(BlockState clicked, BlockPos support) {
        AABB box = clicked.getBoundingBox(level, support);
        if (box == null || box.getAverageEdgeLength() <= 0) {
            throw new IllegalArgumentException("empty_shape");
        }
        return box.getCenter().addVector(support.getX(), support.getY(), support.getZ());
    }
}
