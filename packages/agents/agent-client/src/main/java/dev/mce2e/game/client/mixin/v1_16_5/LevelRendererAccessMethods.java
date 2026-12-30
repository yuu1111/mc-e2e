package dev.mce2e.game.client.mixin.v1_16_5;

import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;

interface LevelRendererAccessMethods {
    @Accessor("chunkRenderDispatcher") ChunkRenderDispatcher mce2e$dispatcher();
}
