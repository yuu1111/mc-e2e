package dev.mce2e.game.client.mixin.v1_17_1;

import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ViewArea.class)
public interface ViewAreaAccess {
    @Invoker("getRenderChunkAt") ChunkRenderDispatcher.RenderChunk mce2e$renderChunkAt(BlockPos pos);
}
