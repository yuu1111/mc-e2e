package dev.mce2e.bridge120.client;

import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.PackResources;

final class ClientPacks {
    private ClientPacks() {}

    static Map<String, List<String>> loaded(Minecraft minecraft) {
        return Map.of("ids", minecraft.getResourceManager().listPacks().map(PackResources::packId).toList());
    }
}
