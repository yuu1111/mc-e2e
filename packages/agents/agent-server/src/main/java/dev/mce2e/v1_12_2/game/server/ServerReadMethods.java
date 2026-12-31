package dev.mce2e.v1_12_2.game.server;

import net.minecraft.entity.EntityList;

class ServerReadMethods {
    static String entityName(Entity entity) {
        ResourceLocation key = EntityList.getKey(entity);
        return key == null && entity instanceof ServerPlayer ? "minecraft:player" : String.valueOf(key);
    }

    private static boolean registered(ResourceLocation id) {
        return EntityList.isRegistered(id);
    }

    private static boolean matches(Entity entity, ResourceLocation id) {
        return entity instanceof ServerPlayer ? "minecraft:player".equals(id.toString()) : id.equals(EntityList.getKey(entity));
    }
}
