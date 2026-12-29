package dev.mce2e.legacy.server.mixin;

import dev.mce2e.legacy.server.TickFreeze;
import net.minecraft.network.protocol.game.ServerboundCustomPayloadPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class PlayerFreezeMixin implements TickFreeze.Subscriber {
    @Unique private volatile boolean mce2e$requested;
    @Unique private boolean mce2e$subscribed;

    @Override
    public boolean mce2e$subscribed() {
        return mce2e$subscribed;
    }

    // Queuing the packet would retain a borrowed buffer past handle() and amplify duplicate requests.
    @Inject(method = "handleCustomPayload", at = @At("HEAD"), cancellable = true)
    private void mce2e$subscribe(ServerboundCustomPayloadPacket packet, CallbackInfo ci) {
        if (!TickFreeze.CHANNEL.equals(packet.getIdentifier())) {
            return;
        }
        ci.cancel();
        if (!mce2e$requested && packet.getData().readableBytes() == 1
                && packet.getData().readUnsignedByte() == TickFreeze.SUBSCRIBE_V1) {
            mce2e$requested = true;
        }
    }

    @Unique
    private static java.net.SocketAddress mce2e$remote(ServerGamePacketListenerImpl listener) {
        return listener.getRemoteAddress();
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void mce2e$syncFreeze(CallbackInfo ci) {
        if (!mce2e$requested || mce2e$subscribed) {
            return;
        }
        ServerGamePacketListenerImpl listener = (ServerGamePacketListenerImpl) (Object) this;
        ServerPlayer player = listener.getPlayer();
        if (player.serverLevel().getServer().isDedicatedServer() && TickFreeze.allowsClient(mce2e$remote(listener))) {
            mce2e$subscribed = true;
            TickFreeze.of(player.serverLevel().getServer()).sync(player, false);
        }
    }
}
