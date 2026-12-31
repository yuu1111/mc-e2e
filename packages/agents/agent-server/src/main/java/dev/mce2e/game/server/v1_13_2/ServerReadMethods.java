package dev.mce2e.game.server.v1_13_2;

class ServerReadMethods {
    private static Iterable<Entity> entities(ServerLevel level, ResourceLocation id) {
        return level.loadedEntityList;
    }
}
