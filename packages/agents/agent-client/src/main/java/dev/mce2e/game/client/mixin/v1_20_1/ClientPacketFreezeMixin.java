package dev.mce2e.game.client.mixin.v1_20_1;

import dev.mce2e.game.server.TickFreeze;
import io.netty.buffer.Unpooled;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.PacketUtils;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ServerboundCustomPayloadPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class ClientPacketFreezeMixin implements TickFreeze.Remote {
    @Unique private boolean mce2e$frozen;
    @Unique private int mce2e$pendingSteps;
    @Unique private volatile boolean mce2e$requested;

    @Inject(method = "handleLogin", at = @At("RETURN"))
    private void mce2e$requestFreeze(ClientboundLoginPacket packet, CallbackInfo ci) {
        ClientPacketListener listener = (ClientPacketListener) (Object) this;
        if (TickFreeze.trustsServer(listener.getConnection().getRemoteAddress())) {
            mce2e$requested = true;
            FriendlyByteBuf data = new FriendlyByteBuf(Unpooled.buffer(1));
            data.writeByte(TickFreeze.SUBSCRIBE_V1);
            listener.send(new ServerboundCustomPayloadPacket(TickFreeze.CHANNEL, data));
        }
    }

    @Inject(method = "handleCustomPayload", at = @At("HEAD"), cancellable = true)
    private void mce2e$syncFreeze(ClientboundCustomPayloadPacket packet, CallbackInfo ci) {
        if (!TickFreeze.CHANNEL.equals(packet.getIdentifier())) {
            return;
        }
        ci.cancel();
        if (!mce2e$requested) {
            return;
        }
        ClientPacketListener listener = (ClientPacketListener) (Object) this;
        PacketUtils.ensureRunningOnSameThread(packet, listener, Minecraft.getInstance());
        if (!listener.getConnection().isConnected() || Minecraft.getInstance().getConnection() != listener) {
            return;
        }
        FriendlyByteBuf data = packet.getData();
        try {
            mce2e$applyFreeze(data);
        } finally {
            data.release();
        }
    }

    @Unique
    private void mce2e$applyFreeze(FriendlyByteBuf data) {
        if (data.readableBytes() != 1) {
            return;
        }
        switch (data.readUnsignedByte()) {
            case TickFreeze.RESUME -> {
                mce2e$frozen = false;
                mce2e$pendingSteps = 0;
            }
            case TickFreeze.FREEZE -> {
                mce2e$frozen = true;
                mce2e$pendingSteps = 0;
            }
            case TickFreeze.STEP -> {
                mce2e$frozen = true;
                if (mce2e$pendingSteps < TickFreeze.MAX_STEPS) {
                    mce2e$pendingSteps++;
                }
            }
        }
    }

    @Override
    public boolean mce2e$pauseClientTick() {
        if (mce2e$pendingSteps > 0) {
            mce2e$pendingSteps--;
            return false;
        }
        return mce2e$frozen;
    }
}
