package dev.mce2e.v1_19_2.connect.game.window.mixin;

import net.minecraft.network.Connection;

@Mixin(Connection.class)
class ConnectMixinMethods {
    @Redirect(method = "connectToServer", at = @At(value = "INVOKE", remap = false,
            target = "Lio/netty/channel/ChannelFuture;syncUninterruptibly()Lio/netty/channel/ChannelFuture;"))
    private static ChannelFuture mce2e$awaitActivation(ChannelFuture future);
}
