package dev.mce2e.legacy.neo;

import dev.mce2e.legacy.client.ClientBridge;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;

@Mod(value = "mce2e121", dist = Dist.CLIENT)
public final class NeoClient {
    public NeoClient() {
        ClientBridge.start();
    }
}
