package dev.mce2e.legacy.server;

class ServerEventSink {
    private static String damageType(DamageSource source) {
        return source.typeHolder().unwrapKey().map(key -> key.location().toString()).orElse("[unregistered]");
    }
}
