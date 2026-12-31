package dev.mce2e.game.server.mixin.v1_20_1_chunkmap;

import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ChunkMap.class)
public interface ChunkMapAccess {
    @Invoker("getChunks") Iterable<ChunkHolder> mce2e$chunks();
    @Invoker("tick") void mce2e$trackEntities();
}
