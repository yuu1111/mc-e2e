package dev.mce2e.shared.v1_16_5;

import dev.mce2e.game.client.mixin.LevelRendererAccess;
import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;

class ClientWorldMethods {
    public static boolean sectionQueueEmpty(Minecraft game) {
        ChunkRenderDispatcher dispatcher = ((LevelRendererAccess) game.levelRenderer).mce2e$dispatcher();
        return dispatcher == null || dispatcher.isQueueEmpty();
    }
}
