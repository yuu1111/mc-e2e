package dev.mce2e.v1_11_2.game.client.mixin;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.minecraft.client.multiplayer.ChunkProviderClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ChunkProviderClient.class)
public interface ClientPacketAccess {
    @Accessor("chunkMapping") Long2ObjectMap<?> mce2e$loadedChunks();
}
