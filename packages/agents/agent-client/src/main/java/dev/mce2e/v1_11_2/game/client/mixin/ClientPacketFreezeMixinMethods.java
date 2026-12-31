package dev.mce2e.v1_11_2.game.client.mixin;

class ClientPacketFreezeMixinMethods {
    @Inject(method = "handleCustomPayload", at = @At("HEAD"), cancellable = true)
    private void mce2e$syncFreeze(ClientboundCustomPayloadPacket packet, CallbackInfo ci) {
        if (!TickFreeze.CHANNEL.toString().equals(packet.getChannelName())) {
            return;
        }
        ci.cancel();
        ClientPacketListener listener = (ClientPacketListener) (Object) this;
        PacketUtils.ensureRunningOnSameThread(packet, listener, Minecraft.getInstance());
        FriendlyByteBuf data = packet.getBufferData();
        try {
            if (mce2e$requested && listener.getConnection().isConnected() && Minecraft.getInstance().getConnection() == listener) {
                mce2e$applyFreeze(data);
            }
        } finally {
            data.release();
        }
    }
}
