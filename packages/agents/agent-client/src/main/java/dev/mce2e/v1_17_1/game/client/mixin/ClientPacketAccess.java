package dev.mce2e.v1_17_1.game.client.mixin;

import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ClientPacketListener.class)
public interface ClientPacketAccess {
    @Accessor("serverChunkRadius") int mce2e$serverChunkRadius();
}
