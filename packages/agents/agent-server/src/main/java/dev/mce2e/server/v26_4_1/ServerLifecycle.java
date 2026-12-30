package dev.mce2e.server.v26_4_1;

import com.mojang.logging.LogUtils;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.http.BridgeHttpServer;
import dev.mce2e.protocol.http.BridgeSettings;
import java.lang.management.ManagementFactory;
import java.nio.file.Path;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;

final class ServerLifecycle {
    private static final Logger LOGGER = LogUtils.getLogger();
    private BridgeHttpServer bridge;
    private MinecraftServer bridgedServer;

    ServerLifecycle() {
        logJvmStart("server-jvm-start");
        logStartup("server-mod-init");
    }

    void start(MinecraftServer server) {
        if (bridge != null) {
            return;
        }
        BridgeHttpServer httpServer = null;
        try {
            Path discoveryFile = server.getServerDirectory().resolve(Protocol.SERVER_DISCOVERY_FILE);
            BridgeSettings settings = BridgeSettings.fromEnvironment("server", Protocol.ENV_SERVER_PREFIX, discoveryFile);
            httpServer = new BridgeHttpServer(settings, McE2EServer.MOD_ID, McE2EServer.modVersion());
            ServerBridge.registerRoutes(httpServer, server);
            int port = httpServer.start();
            bridge = httpServer;
            bridgedServer = server;
            LOGGER.info("mc-e2e server bridge listening on {}:{} (discovery file: {})", Protocol.HOST, port, discoveryFile);
            logStartup("server-ready");
        } catch (Exception e) {
            LOGGER.error("Failed to start mc-e2e server bridge", e);
            if (httpServer != null) {
                httpServer.stop();
            }
        }
    }

    void stop(MinecraftServer server) {
        if (bridge != null && bridgedServer == server) {
            bridge.stop();
            bridge = null;
            bridgedServer = null;
            LOGGER.info("mc-e2e server bridge stopped");
        }
    }

    private static void logJvmStart(String marker) {
        String epoch = System.getenv("MCE2E_LAUNCH_EPOCH_MS");
        if (epoch == null) {
            return;
        }
        try {
            long elapsed = ManagementFactory.getRuntimeMXBean().getStartTime() - Long.parseLong(epoch);
            LOGGER.info("mc-e2e startup: {} {} ms after launch", marker, elapsed);
        } catch (NumberFormatException ignored) {
        }
    }

    private static void logStartup(String marker) {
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
