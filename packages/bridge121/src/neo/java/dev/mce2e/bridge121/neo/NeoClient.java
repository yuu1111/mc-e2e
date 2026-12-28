package dev.mce2e.bridge121.neo;

import dev.mce2e.bridge121.client.ClientBridge;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;

@Mod(value = "mce2e121", dist = Dist.CLIENT)
public final class NeoClient {
    public NeoClient() {
        ClientBridge.start();
    }
}
