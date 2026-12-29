package dev.mce2e.legacy.server;

class ServerEventSink {
    private static String damageType(DamageSource source) {
        return source.getMsgId();
    }
}
