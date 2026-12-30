package dev.mce2e.client.v26_4_1;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import dev.mce2e.client.capture.ScreenshotService;
import dev.mce2e.client.display.DisplayResize;
import dev.mce2e.client.display.FootingRender;
import dev.mce2e.client.display.HeadlessMode;
import dev.mce2e.client.input.GameInput;
import dev.mce2e.client.input.Gameplay;
import dev.mce2e.client.input.ServerActions;
import dev.mce2e.client.observation.ClientLogs;
import dev.mce2e.client.observation.FrameControl;
import dev.mce2e.client.observation.Observation;
import dev.mce2e.client.recording.VideoRecorder;
import dev.mce2e.client.request.RequestFields;
import dev.mce2e.client.ui.UiActions;
import dev.mce2e.client.world.ClientPacks;
import dev.mce2e.client.world.IntegratedWorldCreator;
import dev.mce2e.protocol.Api;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.execution.MainThreadExecutor;
import dev.mce2e.protocol.http.BinaryResponse;
import dev.mce2e.protocol.http.BridgeException;
import dev.mce2e.protocol.http.BridgeHttpServer;
import dev.mce2e.protocol.snapshot.ShotOptions;
import dev.mce2e.shared.ClientHud;
import dev.mce2e.shared.ClientWorld;
import java.lang.reflect.Field;
import java.util.Collection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.player.FirstPersonHandsAndItems;

final class ClientBridge {
    private static final Gson GSON = new Gson();

    private ClientBridge() {}

    static void registerRoutes(BridgeHttpServer server, ScreenshotService screenshotService, FootingRender footing) {
        Minecraft minecraft = Minecraft.getInstance();
        MainThreadExecutor mainThread = new MainThreadExecutor(minecraft::execute, Protocol.CLIENT_TIMEOUT_MS);
        server.register("GET", "/state", request -> state(mainThread, footing));
        dev.mce2e.protocol.GameEvents.register(server, true, ClientLogs.stream());
        FrameControl.register(server, mainThread);
        server.register("POST", "/resize", request -> DisplayResize.execute(request, mainThread));
        server.register("POST", "/goto", request -> ServerActions.navigate(request, mainThread));
        UiActions.register(server, mainThread);
        VideoRecorder.register(server, screenshotService::capture);
        server.register("POST", "/key", request -> input("key", request));
        server.register("POST", "/mouse", request -> input("mouse", request));
        server.register("POST", "/gameplay", request -> {
            String action = RequestFields.requiredString(request, "action");
            return switch (action) {
                case "give", "teleport" -> ServerActions.send(request, mainThread);
                case "look", "move", "interact", "place", "dig", "attack" -> Gameplay.execute(request);
                default -> throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Unknown gameplay action");
            };
        });
        server.register("POST", "/observe", Gameplay::observe);
        server.register("GET", "/packs", request -> mainThread.call(() -> ClientPacks.loaded(minecraft)));
        Observation.register(server, McE2EClient::modClasses);
        server.register("POST", "/screenshot", request -> screenshot(screenshotService, request));
        server.register("POST", "/quit", request -> quit(mainThread));
        server.register("POST", "/world/create", new IntegratedWorldCreator(minecraft)::create);
        server.register("POST", "/toasts/clear", request -> clearToasts(mainThread));
        server.register("POST", "/hud/vignette/settle", request -> settleVignette(mainThread));
    }

    private static JsonObject clearToasts(MainThreadExecutor mainThread) {
        return mainThread.call(() -> {
            ClientHud.INSTANCE.clearToasts(Minecraft.getInstance());
            JsonObject result = new JsonObject();
            result.addProperty("cleared", true);
            return result;
        });
    }

    private static JsonObject settleVignette(MainThreadExecutor mainThread) {
        return mainThread.call(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            JsonObject result = new JsonObject();
            if (minecraft.player == null || minecraft.level == null) {
                result.addProperty("settled", false);
                return result;
            }
            float target = ClientWorld.settleVignette(minecraft);
            result.addProperty("settled", true);
            result.addProperty("vignetteBrightness", target);
            return result;
        });
    }

    private static JsonObject quit(MainThreadExecutor mainThread) {
        return mainThread.call(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            minecraft.execute(minecraft::stop);
            JsonObject result = new JsonObject();
            result.addProperty("stopping", true);
            return result;
        });
    }

    private static BinaryResponse screenshot(ScreenshotService screenshotService, JsonObject request) {
        int settleFrames = RequestFields.optionalInt(request, "settleFrames", 1, 0, Protocol.MAX_SETTLE_FRAMES);
        boolean freezePanorama = RequestFields.optionalBoolean(request, "freezePanorama", false);
        ShotOptions options;
        try {
            options = ShotOptions.parse(request);
        } catch (IllegalArgumentException failure) {
            throw BridgeException.badRequest(Protocol.INVALID_REQUEST, failure.getMessage());
        }
        return screenshotService.capture(settleFrames, freezePanorama, options);
    }

    private static JsonObject state(MainThreadExecutor mainThread, FootingRender footing) {
        return mainThread.call(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            Screen screen = ClientHud.INSTANCE.screen(minecraft);
            int loadedChunks = 0;
            int maxChunks = 0;
            if (minecraft.level != null && minecraft.level.getChunkSource() instanceof ClientChunkCache chunkCache) {
                loadedChunks = chunkCache.getLoadedChunksCount();
                maxChunks = chunkCache.getMaxChunksCount();
            }
            int renderDistance = minecraft.options.getEffectiveRenderDistance();
            int expectedChunks = (2 * renderDistance + 1) * (2 * renderDistance + 1);
            boolean chunksLoaded = loadedChunks >= expectedChunks;
            boolean sectionQueueEmpty = ClientWorld.sectionQueueEmpty(minecraft);
            boolean playerSectionCompiled = ClientWorld.playerSectionReady(minecraft);
            FootingRender.Diagnostics diagnostics = footing.diagnostics(minecraft);
            Api.ClientState state = new Api.ClientState(
                    minecraft.level != null,
                    screen == null ? null : screen.getClass().getSimpleName(),
                    screen == null ? null : screen.getTitle().getString(),
                    minecraft.player == null ? null : minecraft.player.getName().getString(),
                    ClientWorld.dimension(minecraft),
                    minecraft.getSingleplayerServer() != null,
                    minecraft.gui.overlay() == null ? null : minecraft.gui.overlay().getClass().getSimpleName(),
                    minecraft.player == null ? null : minecraft.player.getX(),
                    minecraft.player == null ? null : minecraft.player.getY(),
                    minecraft.player == null ? null : minecraft.player.getZ(),
                    minecraft.player == null ? null : minecraft.player.getYRot(),
                    minecraft.player == null ? null : minecraft.player.getXRot(),
                    loadedChunks,
                    maxChunks,
                    renderDistance,
                    expectedChunks,
                    chunksLoaded,
                    sectionQueueEmpty,
                    playerSectionCompiled,
                    diagnostics.rendered(),
                    titleFadeComplete(screen),
                    firstPersonSettled(minecraft),
                    notificationsClear(minecraft),
                    HeadlessMode.requested(),
                    HeadlessMode.windowHidden(minecraft),
                    HeadlessMode.windowFocused(minecraft),
                    HeadlessMode.windowMouseGrabbed(minecraft),
                    HeadlessMode.windowMouseRelativeMode(minecraft)
            );
            JsonObject result = GSON.toJsonTree(state).getAsJsonObject();
            result.add("footingRender", GSON.toJsonTree(diagnostics));
            return result;
        });
    }

    private static boolean firstPersonSettled(Minecraft minecraft) {
        if (minecraft.player == null) {
            return true;
        }
        try {
            FirstPersonHandsAndItems hands = minecraft.player.firstPersonHandsAndItems();
            Field mainHandHeight = FirstPersonHandsAndItems.class.getDeclaredField("mainHandHeight");
            Field oldMainHandHeight = FirstPersonHandsAndItems.class.getDeclaredField("oMainHandHeight");
            Field offHandHeight = FirstPersonHandsAndItems.class.getDeclaredField("offHandHeight");
            Field oldOffHandHeight = FirstPersonHandsAndItems.class.getDeclaredField("oOffHandHeight");
            Field toolHighlightTimer = Hud.class.getDeclaredField("toolHighlightTimer");
            mainHandHeight.setAccessible(true);
            oldMainHandHeight.setAccessible(true);
            offHandHeight.setAccessible(true);
            oldOffHandHeight.setAccessible(true);
            toolHighlightTimer.setAccessible(true);
            boolean heightsSettled = mainHandHeight.getFloat(hands) >= 0.999F
                    && oldMainHandHeight.getFloat(hands) >= 0.999F
                    && offHandHeight.getFloat(hands) >= 0.999F
                    && oldOffHandHeight.getFloat(hands) >= 0.999F;
            boolean notSwinging = minecraft.player.getCurrentSwing() == null;
            boolean attackReady = minecraft.player.getAttackStrengthScale(1.0F) >= 0.999F;
            boolean tooltipSettled = toolHighlightTimer.getInt(minecraft.gui.hud) <= 0;
            return heightsSettled && notSwinging && attackReady && tooltipSettled;
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    private static boolean notificationsClear(Minecraft minecraft) {
        try {
            ToastManager manager = minecraft.gui.toastManager();
            Field visibleToasts = ToastManager.class.getDeclaredField("visibleToasts");
            Field queued = ToastManager.class.getDeclaredField("queued");
            visibleToasts.setAccessible(true);
            queued.setAccessible(true);
            return ((Collection<?>) visibleToasts.get(manager)).isEmpty()
                    && ((Collection<?>) queued.get(manager)).isEmpty();
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    private static boolean titleFadeComplete(Screen screen) {
        if (!(screen instanceof TitleScreen)) {
            return true;
        }
        try {
            Field fading = TitleScreen.class.getDeclaredField("fading");
            fading.setAccessible(true);
            return !fading.getBoolean(screen);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    private static JsonObject input(String action, JsonObject request) {
        request.addProperty("action", action);
        return GameInput.execute(request);
    }
}
