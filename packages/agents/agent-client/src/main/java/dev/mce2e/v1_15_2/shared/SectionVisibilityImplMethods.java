package dev.mce2e.v1_15_2.shared;

class SectionVisibilityImplMethods {
    @Override
    public boolean ready(Minecraft game) {
        ViewArea area = ((LevelRendererAccess) game.levelRenderer).mce2e$viewArea();
        if (area == null) {
            return false;
        }
        ChunkRenderDispatcher.RenderChunk chunk = ((ViewAreaAccess) area)
                .mce2e$renderChunkAt(game.player.getCommandSenderBlockPosition());
        return chunk != null && chunk.getCompiledChunk() != ChunkRenderDispatcher.CompiledChunk.UNCOMPILED;
    }
}
