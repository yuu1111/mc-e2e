package dev.mce2e.v1_12_2.game.server.mixin;

class PlayerFreezeMixinMethods {
    @Unique
    private static boolean mce2e$freezeChannel(PayloadAccess payload) {
        return TickFreeze.CHANNEL.toString().equals(payload.mce2e$identifier());
    }
}
