package dev.mce2e.game.client.mixin.v1_12_2;

class ClientPacketFreezeMixinMethods {
    @Inject(method = "handleJoinGame", at = @At("RETURN"))
    private void mce2e$requestFreeze(ClientboundLoginPacket packet, CallbackInfo ci) {
        ClientPacketListener listener = (ClientPacketListener) (Object) this;
        if (TickFreeze.trustsServer(listener.getConnection().getRemoteAddress())) {
            mce2e$requested = true;
            FriendlyByteBuf data = new FriendlyByteBuf(Unpooled.buffer(1));
            data.writeByte(TickFreeze.SUBSCRIBE_V1);
            listener.send(new ServerboundCustomPayloadPacket(TickFreeze.CHANNEL.toString(), data));
        }
    }

    @Inject(method = "handleCustomPayload", at = @At("HEAD"), cancellable = true)
    private void mce2e$syncFreeze(ClientboundCustomPayloadPacket packet, CallbackInfo ci) {
        if (!TickFreeze.CHANNEL.toString().equals(packet.getChannelName())) {
            return;
        }
        ci.cancel();
        if (!mce2e$requested) {
            return;
        }
        ClientPacketListener listener = (ClientPacketListener) (Object) this;
        PacketUtils.ensureRunningOnSameThread(packet, listener, Minecraft.getInstance());
        if (listener.getConnection().isConnected() && Minecraft.getInstance().getConnection() == listener) {
            // Releasing here would double-release the buffer owned by SPacketCustomPayload.
            mce2e$applyFreeze(packet.getBufferData());
        }
    }
}
