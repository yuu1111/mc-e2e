package dev.mce2e.v1_14_4.shared;

import net.minecraft.client.renderer.chunk.CompiledChunk;
import net.minecraft.client.renderer.chunk.RenderChunk;

class SectionVisibilityImplMethods {
    @Override
    public boolean ready(Minecraft game) {
        ViewArea area = ((LevelRendererAccess) game.levelRenderer).mce2e$viewArea();
        if (area == null) {
            return false;
        }
        RenderChunk chunk = ((ViewAreaAccess) area)
                .mce2e$renderChunkAt(game.player.getCommandSenderBlockPosition());
        return chunk != null && chunk.getCompiledChunk() != CompiledChunk.UNCOMPILED;
    }
}
