package dev.mce2e.game.server.v1_20_1;

class ServerEventSinkMethods {
    private static String damageType(DamageSource source) {
        return source.typeHolder().unwrapKey().map(key -> key.location().toString()).orElse("[unregistered]");
    }
}
