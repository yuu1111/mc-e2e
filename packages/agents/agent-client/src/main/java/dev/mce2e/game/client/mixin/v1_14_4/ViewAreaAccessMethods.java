package dev.mce2e.game.client.mixin.v1_14_4;

import net.minecraft.client.renderer.chunk.RenderChunk;

interface ViewAreaAccessMethods {
    @Invoker("getRenderChunkAt") RenderChunk mce2e$renderChunkAt(BlockPos pos);
}
