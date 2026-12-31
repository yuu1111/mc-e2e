package dev.mce2e.v1_15_2.game.server;

import net.minecraft.world.level.storage.LevelData;

class ServerReadMethods {
    private static Map<String, ?> world(ServerLevel level, NbtProjection projection) {
        MinecraftServer server = level.getServer();
        LevelData data = level.getLevelData();
        CompoundTag tag = data.createTag(data.getLoadedPlayerTag());
        return projection.success(Map.of(
                "dimension", ServerBridge.dimensionId(level).toString(),
                "difficulty", ServerBridge.difficultyName(data.getDifficulty()),
                "tickFrozen", ServerBridge.frozen(server),
                "gameTime", level.getGameTime(),
                "dayTime", level.getDayTime(),
                "nbt", projection.project(tag)));
    }

    private static Iterable<Entity> entities(ServerLevel level, ResourceLocation id) {
        return level.getEntities(BuiltInRegistries.ENTITY_TYPE.get(id), entity -> true);
    }
}
