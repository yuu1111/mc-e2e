package dev.mce2e.v1_20_1.connect.game.window.mixin;

import io.netty.channel.ChannelFuture;
import io.netty.channel.EventLoop;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "net.minecraft.client.gui.screens.ConnectScreen$1", remap = false)
abstract class ConnectMixin {
    @Redirect(method = "run", at = @At(value = "INVOKE",
            target = "Lio/netty/channel/ChannelFuture;syncUninterruptibly()Lio/netty/channel/ChannelFuture;"))
    private ChannelFuture mce2e$awaitActivation(ChannelFuture future) {
        future.syncUninterruptibly();
        EventLoop loop = future.channel().eventLoop();
        if (!loop.inEventLoop()) {
            loop.submit(() -> {}).syncUninterruptibly();
        }
        return future;
    }
}
