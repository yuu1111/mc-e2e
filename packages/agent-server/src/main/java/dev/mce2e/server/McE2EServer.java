package dev.mce2e.server;

import com.mojang.logging.LogUtils;
import dev.mce2e.protocol.BridgeHttpServer;
import dev.mce2e.protocol.BridgeSettings;
import dev.mce2e.protocol.Protocol;
import java.lang.management.ManagementFactory;
import java.nio.file.Path;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import org.slf4j.Logger;

@Mod(McE2EServer.MOD_ID)
public final class McE2EServer {
    public static final String MOD_ID = "mce2e_server";
    private static final Logger LOGGER = LogUtils.getLogger();
    private BridgeHttpServer bridge;
    private MinecraftServer bridgedServer;

    public McE2EServer(IEventBus modEventBus) {
        logJvmStart("server-jvm-start");
        logStartup("server-mod-init");
        ServerEvents.register();
        NeoForge.EVENT_BUS.addListener(this::onServerStarted);
        NeoForge.EVENT_BUS.addListener(this::onServerStopping);
    }

    private void onServerStarted(ServerStartedEvent event) {
        if (bridge != null) {
            return;
        }
        MinecraftServer server = event.getServer();
        BridgeHttpServer httpServer = null;
        try {
            Path discoveryFile = server.getServerDirectory().resolve(Protocol.SERVER_DISCOVERY_FILE);
            BridgeSettings settings = BridgeSettings.fromEnvironment("server", Protocol.ENV_SERVER_PREFIX, discoveryFile);
            httpServer = new BridgeHttpServer(settings, MOD_ID, modVersion());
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

    private void onServerStopping(ServerStoppingEvent event) {
        if (bridge != null && bridgedServer == event.getServer()) {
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

    private static String modVersion() {
        return ModList.get().getModContainerById(MOD_ID).map(container -> container.getModInfo().getVersion().toString()).orElse("unknown");
    }
}
