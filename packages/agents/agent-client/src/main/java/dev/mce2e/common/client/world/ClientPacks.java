package dev.mce2e.common.client.world;

import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.PackResources;

public final class ClientPacks {
    private ClientPacks() {}

    public static Map<String, List<String>> loaded(Minecraft minecraft) {
        return Map.of("ids", minecraft.getResourceManager().listPacks().map(PackResources::packId).toList());
    }
}
