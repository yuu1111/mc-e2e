package dev.mce2e.game.server.mixin.v1_12_2;

class PlayerFreezeMixinMethods {
    @Unique
    private static boolean mce2e$freezeChannel(PayloadAccess payload) {
        return TickFreeze.CHANNEL.toString().equals(payload.mce2e$identifier());
    }
}
