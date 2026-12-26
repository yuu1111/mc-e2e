package dev.mce2e.client;

import com.mojang.logging.LogUtils;
import dev.mce2e.protocol.BridgeHttpServer;
import dev.mce2e.protocol.BridgeSettings;
import dev.mce2e.protocol.Protocol;
import java.lang.management.ManagementFactory;
import java.nio.file.Path;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.lifecycle.ClientStartedEvent;
import net.neoforged.neoforge.client.event.lifecycle.ClientStoppingEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;

@Mod(value = McE2EClient.MOD_ID, dist = Dist.CLIENT)
public final class McE2EClient {
    public static final String MOD_ID = "mce2e_client";
    private static final Logger LOGGER = LogUtils.getLogger();
    private BridgeHttpServer bridge;

    public McE2EClient(IEventBus modEventBus) {
        logJvmStart("client-jvm-start");
        logStartup("client-mod-init");
        HeadlessMode.installHints();
        ClientEvents.register();
        NeoForge.EVENT_BUS.addListener(this::onClientStarted);
        NeoForge.EVENT_BUS.addListener(this::onClientStopping);
        NeoForge.EVENT_BUS.addListener(this::onClientTick);
    }

    private void onClientStarted(ClientStartedEvent event) {
        event.getClient().options.pauseOnLostFocus = false;
        HeadlessMode.activate(event.getClient());
        logStartup("client-started");
        if (bridge != null) {
            return;
        }
        BridgeHttpServer server = null;
        try {
            Path discoveryFile = event.getClient().gameDirectory.toPath().resolve(Protocol.CLIENT_DISCOVERY_FILE);
            BridgeSettings settings = BridgeSettings.fromEnvironment("client", Protocol.ENV_CLIENT_PREFIX, discoveryFile);
            server = new BridgeHttpServer(settings, MOD_ID, modVersion());
            ScreenshotService screenshotService = new ScreenshotService(event.getClient());
            NeoForge.EVENT_BUS.addListener(screenshotService::afterLevel);
            NeoForge.EVENT_BUS.addListener(screenshotService::onRenderFramePost);
            NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Post frame) -> Observation.frame());
            var footing = new FootingRender();
            NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Pre frame) -> footing.beginFrame(Minecraft.getInstance()));
            NeoForge.EVENT_BUS.addListener(footing::afterOpaque);
            ClientBridge.registerRoutes(server, screenshotService, footing);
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

    private void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        HeadlessMode.guard(minecraft);
        GameInput.tick(minecraft);
        Gameplay.tick(minecraft);
        Navigation.tick(minecraft);
        ClientEvents.tick(minecraft);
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

    private void onClientStopping(ClientStoppingEvent event) {
        if (bridge != null) {
            bridge.stop();
            bridge = null;
            LOGGER.info("mc-e2e client bridge stopped");
        }
    }

    private static String modVersion() {
        return ModList.get().getModContainerById(MOD_ID).map(container -> container.getModInfo().getVersion().toString()).orElse("unknown");
    }
}
