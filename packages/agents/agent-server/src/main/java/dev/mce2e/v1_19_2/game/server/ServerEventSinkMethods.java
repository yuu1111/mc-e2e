package dev.mce2e.v1_19_2.game.server;

class ServerEventSinkMethods {
    private static String damageType(DamageSource source) {
        return source.getMsgId();
    }
}
