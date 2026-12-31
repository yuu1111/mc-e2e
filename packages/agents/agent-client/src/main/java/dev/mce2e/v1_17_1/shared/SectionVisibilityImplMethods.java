package dev.mce2e.v1_17_1.shared;

import dev.mce2e.game.client.mixin.LevelRendererAccess;
import dev.mce2e.game.client.mixin.ViewAreaAccess;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;

class SectionVisibilityImplMethods {
    @Override
    public boolean ready(Minecraft game) {
        ViewArea area = ((LevelRendererAccess) game.levelRenderer).mce2e$viewArea();
        if (area == null) {
            return false;
        }
        ChunkRenderDispatcher.RenderChunk chunk = ((ViewAreaAccess) area).mce2e$renderChunkAt(game.player.blockPosition());
        return chunk != null && chunk.getCompiledChunk() != ChunkRenderDispatcher.CompiledChunk.UNCOMPILED;
    }
}
