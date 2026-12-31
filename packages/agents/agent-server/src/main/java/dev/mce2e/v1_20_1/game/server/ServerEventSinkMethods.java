package dev.mce2e.v1_20_1.game.server;

class ServerEventSinkMethods {
    private static String damageType(DamageSource source) {
        return source.typeHolder().unwrapKey().map(key -> key.location().toString()).orElse("[unregistered]");
    }
}
