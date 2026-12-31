package dev.mce2e.v1_13_2.game.server;

class ServerReadMethods {
    private static Iterable<Entity> entities(ServerLevel level, ResourceLocation id) {
        return level.loadedEntityList;
    }
}
