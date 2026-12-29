package dev.mce2e.legacy.client.mixin;

import dev.mce2e.legacy.server.TickFreeze;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.PacketUtils;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class ClientPacketFreezeMixin implements TickFreeze.Remote {
    @Unique private boolean mce2e$frozen;
    @Unique private long mce2e$pendingSteps;

    @Inject(method = "handleCustomPayload", at = @At("HEAD"), cancellable = true)
    private void mce2e$syncFreeze(ClientboundCustomPayloadPacket packet, CallbackInfo ci) {
        if (!TickFreeze.CHANNEL.equals(packet.getIdentifier())) {
            return;
        }
        ClientPacketListener listener = (ClientPacketListener) (Object) this;
        PacketUtils.ensureRunningOnSameThread(packet, listener, Minecraft.getInstance());
        ci.cancel();
        if (!TickFreeze.isLocal(listener.getConnection().getRemoteAddress())) {
            return;
        }
        FriendlyByteBuf data = packet.getData();
        try {
            if (data.readableBytes() != 1) {
                return;
            }
            switch (data.readUnsignedByte()) {
                case TickFreeze.RESUME -> {
                    mce2e$frozen = false;
                    mce2e$pendingSteps = 0;
                }
                case TickFreeze.FREEZE -> mce2e$frozen = true;
                case TickFreeze.STEP -> {
                    mce2e$frozen = true;
                    mce2e$pendingSteps++;
                }
            }
        } finally {
            data.release();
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
