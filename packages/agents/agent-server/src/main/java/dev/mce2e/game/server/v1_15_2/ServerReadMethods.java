package dev.mce2e.game.server.v1_15_2;

import net.minecraft.world.level.storage.LevelData;

class ServerReadMethods {
    private static Map<String, ?> world(ServerLevel level, NbtProjection projection) {
        MinecraftServer server = level.getServer();
        LevelData data = level.getLevelData();
        CompoundTag tag = data.createTag(data.getLoadedPlayerTag());
        return projection.success(Map.of(
                "dimension", ServerBridge.dimensionId(level).toString(),
                "difficulty", data.getDifficulty().getKey(),
                "tickFrozen", ServerBridge.frozen(server),
                "gameTime", level.getGameTime(),
                "dayTime", level.getDayTime(),
                "nbt", projection.project(tag)));
    }

    private static Iterable<Entity> entities(ServerLevel level, EntityType<?> type) {
        return level.getEntities(type, entity -> true);
    }
}
