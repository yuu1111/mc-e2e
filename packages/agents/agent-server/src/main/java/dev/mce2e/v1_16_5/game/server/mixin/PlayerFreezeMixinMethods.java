package dev.mce2e.v1_16_5.game.server.mixin;

class PlayerFreezeMixinMethods {
    @Unique
    private static boolean mce2e$freezeChannel(PayloadAccess payload) {
        return TickFreeze.CHANNEL.equals(payload.mce2e$identifier());
    }

    @Inject(method = "handleCustomPayload", at = @At("HEAD"), cancellable = true)
    private void mce2e$subscribe(ServerboundCustomPayloadPacket packet, CallbackInfo ci) {
        PayloadAccess payload = (PayloadAccess) (Object) packet;
        if (!mce2e$freezeChannel(payload)) {
            return;
        }
        ci.cancel();
        if (!mce2e$requested && payload.mce2e$data().readableBytes() == 1
                && payload.mce2e$data().readUnsignedByte() == TickFreeze.SUBSCRIBE_V1) {
            mce2e$requested = true;
        }
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void mce2e$syncFreeze(CallbackInfo ci) {
        if (!mce2e$requested || mce2e$subscribed) {
            return;
        }
        ServerGamePacketListenerImpl listener = (ServerGamePacketListenerImpl) (Object) this;
        ServerPlayer player = listener.player;
        if (player.getLevel().getServer().isDedicatedServer() && TickFreeze.allowsClient(mce2e$remote(listener))) {
            mce2e$subscribed = true;
            TickFreeze.of(player.getLevel().getServer()).sync(player, false);
        }
    }
}
