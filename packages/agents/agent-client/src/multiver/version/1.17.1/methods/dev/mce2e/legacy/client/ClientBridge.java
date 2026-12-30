package dev.mce2e.legacy.client;

import dev.mce2e.legacy.client.mixin.ClientPacketAccess;
import net.minecraft.util.Mth;

class ClientBridge {
    private static int renderDistance(Minecraft minecraft) {
        int requested = minecraft.options.renderDistance;
        if (minecraft.getConnection() == null) {
            return requested;
        }
        int radius = ((ClientPacketAccess) minecraft.getConnection()).mce2e$serverChunkRadius();
        return radius > 0 ? Math.min(requested, radius) : requested;
    }

    private static int expectedChunks(int renderDistance) {
        int diameter = 2 * Mth.clamp(renderDistance + 1, 3, 33) + 1;
        return diameter * diameter;
    }
}
