package dev.mce2e.legacy.client;

import dev.mce2e.client.observation.ClientLogs;
import dev.mce2e.client.observation.FrameControl;
import dev.mce2e.client.observation.Observation;
import dev.mce2e.client.recording.VideoRecorder;
import dev.mce2e.protocol.GameEvents;
import dev.mce2e.protocol.http.BridgeHttpServer;
import dev.mce2e.protocol.snapshot.ShotOptions;
import java.util.function.Predicate;

public final class LegacyObservation {
    private LegacyObservation() {}

    public static void register(BridgeHttpServer bridge, dev.mce2e.protocol.execution.MainThreadExecutor mainThread, ScreenshotService shots) {
        GameEvents.register(bridge, true, ClientLogs.stream());
        Observation.register(bridge, LegacyObservation::modClasses);
        FrameControl.register(bridge, mainThread);
        bridge.register("POST", "/resize", request -> LegacyResize.execute(request, mainThread));
        VideoRecorder.register(bridge, (frames, freeze) ->
                shots.capture(frames, freeze, new ShotOptions(ShotOptions.DEFAULT_STAGE, null)));
    }

    public static void frame() {
        FrameControl.rendered();
        Observation.frame();
    }

    private static Predicate<String> modClasses(String id) {
        return logger -> (id.equals("mce2e_client") || id.equals(ClientBridge.modId()))
                && logger.startsWith("dev.mce2e.legacy.client.");
    }

    public static void logStartup(String milestone) {
        com.mojang.logging.LogUtils.getLogger().info("mc-e2e: {}", milestone);
    }
}
