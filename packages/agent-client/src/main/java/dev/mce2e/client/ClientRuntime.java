package dev.mce2e.client;

import com.mojang.logging.LogUtils;
import dev.mce2e.protocol.BridgeHttpServer;
import dev.mce2e.protocol.BridgeSettings;
import dev.mce2e.protocol.Protocol;
import java.lang.management.ManagementFactory;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.slf4j.Logger;

final class ClientRuntime {
    private static final Logger LOGGER = LogUtils.getLogger();
    private final FootingRender footing = new FootingRender();
    private BridgeHttpServer bridge;
    private ScreenshotService screenshots;
    private boolean firstTick = true;

    void initialize() {
        logJvmStart("client-jvm-start");
        logStartup("client-mod-init");
        HeadlessMode.installHints();
        ClientEvents.register();
    }

    void start(Minecraft minecraft) {
        minecraft.options.pauseOnLostFocus = false;
        HeadlessMode.activate(minecraft);
        logStartup("client-started");
        if (bridge != null) {
            return;
        }
        BridgeHttpServer server = null;
        try {
            Path discoveryFile = minecraft.gameDirectory.toPath().resolve(Protocol.CLIENT_DISCOVERY_FILE);
            BridgeSettings settings = BridgeSettings.fromEnvironment("client", Protocol.ENV_CLIENT_PREFIX, discoveryFile);
            server = new BridgeHttpServer(settings, McE2EClient.MOD_ID, McE2EClient.modVersion());
            screenshots = new ScreenshotService(minecraft);
            ClientBridge.registerRoutes(server, screenshots, footing);
            int port = server.start();
            bridge = server;
            LOGGER.info("mc-e2e client bridge listening on {}:{} (discovery file: {})", Protocol.HOST, port, discoveryFile);
        } catch (Exception e) {
            LOGGER.error("Failed to start mc-e2e client bridge", e);
            if (server != null) {
                server.stop();
            }
        }
    }

    void beginFrame() {
        footing.beginFrame(Minecraft.getInstance());
    }

    void afterOpaque(LevelRenderer renderer, LevelRenderState state) {
        footing.afterOpaque(renderer, state);
    }

    void afterLevel() {
        if (screenshots != null) {
            screenshots.afterLevel();
        }
    }

    void endFrame() {
        if (screenshots == null) {
            return;
        }
        screenshots.onRenderFramePost();
        Observation.frame();
        FrameControl.rendered();
    }

    void tick(Minecraft minecraft) {
        if (firstTick) {
            firstTick = false;
            logStartup("first-tick");
        }
        HeadlessMode.guard(minecraft);
        GameInput.tick(minecraft);
        Gameplay.tick(minecraft);
        Navigation.tick(minecraft);
        ClientEventSink.tick(minecraft);
        if (minecraft.mouseHandler.isMouseGrabbed()) {
            minecraft.mouseHandler.releaseMouse();
        }
        if (HeadlessMode.active()) {
            HeadlessMode.releaseMouse();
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

    static void logStartup(String marker) {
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

    void stop() {
        if (bridge != null) {
            bridge.stop();
            bridge = null;
            LOGGER.info("mc-e2e client bridge stopped");
        }
    }
}
