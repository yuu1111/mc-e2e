package dev.mce2e.game.client.mixin.v1_17_1;

import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ClientPacketListener.class)
public interface ClientPacketAccess {
    @Accessor("serverChunkRadius") int mce2e$serverChunkRadius();
}
