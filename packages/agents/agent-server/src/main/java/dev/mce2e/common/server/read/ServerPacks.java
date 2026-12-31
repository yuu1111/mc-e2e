package dev.mce2e.common.server.read;

import java.util.List;
import java.util.Map;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.PackResources;

public final class ServerPacks {
    private ServerPacks() {}

    public static Map<String, List<String>> loaded(MinecraftServer server) {
        return Map.of("ids", server.getResourceManager().listPacks().map(PackResources::packId).toList());
    }
}
