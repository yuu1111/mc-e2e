package dev.mce2e.v1_16_5.game.client.mixin;

import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;

interface LevelRendererAccessMethods {
    @Accessor("chunkRenderDispatcher") ChunkRenderDispatcher mce2e$dispatcher();
}
