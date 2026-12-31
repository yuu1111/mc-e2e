package dev.mce2e.v1_14_4.game.client.mixin;

import net.minecraft.client.renderer.chunk.RenderChunk;

interface ViewAreaAccessMethods {
    @Invoker("getRenderChunkAt") RenderChunk mce2e$renderChunkAt(BlockPos pos);
}
