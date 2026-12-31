package dev.mce2e.v1_21_1.game.server.mixin;

import io.netty.channel.ChannelFuture;
import java.util.List;
import net.minecraft.server.network.ServerConnectionListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ServerConnectionListener.class)
public interface ConnectionAccess {
    @Accessor("channels")
    List<ChannelFuture> mce2e$channels();
}
