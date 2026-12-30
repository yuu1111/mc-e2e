package dev.mce2e.game.server.v1_19_2;

class ServerEventSinkMethods {
    private static String damageType(DamageSource source) {
        return source.getMsgId();
    }
}
