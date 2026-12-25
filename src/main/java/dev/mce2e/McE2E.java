package dev.mce2e;

import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

@Mod(McE2E.MOD_ID)
public final class McE2E {
    public static final String MOD_ID = "mce2e";
    private static final Logger LOGGER = LogUtils.getLogger();

    public McE2E(IEventBus modEventBus) {
        LOGGER.info("mc-e2e loaded");
    }
}
