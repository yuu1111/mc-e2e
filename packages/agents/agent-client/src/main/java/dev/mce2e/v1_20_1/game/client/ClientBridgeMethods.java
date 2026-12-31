package dev.mce2e.v1_20_1.game.client;

import net.minecraft.server.level.ChunkMap;

class ClientBridgeMethods {
    static String modId() {
        return "mce2e120";
    }

    private static int expectedChunks(int renderDistance) {
        int expectedChunks = 0;
        for (int x = -renderDistance - 1; x <= renderDistance + 1; x++) {
            for (int z = -renderDistance - 1; z <= renderDistance + 1; z++) {
                if (ChunkMap.isChunkInRange(x, z, 0, 0, renderDistance)) {
                    expectedChunks++;
                }
            }
        }
        return expectedChunks;
    }

    private static boolean titleSettled(TitleAccess title) {
        long start = title.mce2e$fadeInStart();
        return !title.mce2e$fading() || (start != 0 && net.minecraft.Util.getMillis() - start >= 2000);
    }
}
