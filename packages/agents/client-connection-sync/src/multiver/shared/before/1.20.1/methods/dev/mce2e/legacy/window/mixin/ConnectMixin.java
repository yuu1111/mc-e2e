package dev.mce2e.legacy.window.mixin;

import net.minecraft.network.Connection;

@Mixin(Connection.class)
class ConnectMixin {
    @Redirect(method = "connectToServer", at = @At(value = "INVOKE", remap = false,
            target = "Lio/netty/channel/ChannelFuture;syncUninterruptibly()Lio/netty/channel/ChannelFuture;"))
    private static ChannelFuture mce2e$awaitActivation(ChannelFuture future);
}
