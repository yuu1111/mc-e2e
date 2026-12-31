package dev.mce2e.v1_10_2.game.server;

import dev.mce2e.shared.EntityNames;

class ServerReadMethods {
    static String entityName(Entity entity) {
        return EntityNames.id(entity);
    }

    private static boolean registered(ResourceLocation id) {
        return EntityNames.registered(id.toString());
    }

    private static boolean matches(Entity entity, ResourceLocation id) {
        return id.toString().equals(entityName(entity));
    }
}
