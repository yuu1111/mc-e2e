package dev.mce2e.v1_21_1.log.client.observation;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

public final class StartupLog {
    private static final Logger LOGGER = LogUtils.getLogger();

    private StartupLog() {}

    public static void mark(String marker) {
        String epoch = System.getenv("MCE2E_LAUNCH_EPOCH_MS");
        if (epoch == null) {
            return;
        }
        try {
            long elapsed = System.currentTimeMillis() - Long.parseLong(epoch);
            LOGGER.info("mc-e2e startup: {} {} ms after launch", marker, elapsed);
        } catch (NumberFormatException ignored) {
        }
    }
}
