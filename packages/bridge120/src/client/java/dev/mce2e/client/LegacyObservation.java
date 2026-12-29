package dev.mce2e.client;

import dev.mce2e.protocol.BinaryResponse;
import dev.mce2e.protocol.BridgeHttpServer;
import dev.mce2e.protocol.GameEvents;
import dev.mce2e.protocol.ShotOptions;
import java.util.function.Predicate;

public final class LegacyObservation {
    private LegacyObservation() {}

    public static void register(BridgeHttpServer bridge, dev.mce2e.protocol.MainThreadExecutor mainThread, dev.mce2e.bridge120.client.ScreenshotService shots) {
        GameEvents.register(bridge, true, ClientLogs.stream());
        Observation.register(bridge);
        FrameControl.register(bridge, mainThread);
        bridge.register("POST", "/resize", request -> LegacyResize.execute(request, mainThread));
        VideoRecorder.register(bridge, new ScreenshotService(shots));
    }

    public static void frame() {
        FrameControl.rendered();
        Observation.frame();
    }
}

record ScreenshotService(dev.mce2e.bridge120.client.ScreenshotService shots) {
    BinaryResponse capture(int frames, boolean freeze) {
        return shots.capture(frames, freeze, new ShotOptions(ShotOptions.DEFAULT_STAGE, null));
    }
}

final class McE2EClient {
    static Predicate<String> modClasses(String id) {
        return logger -> (id.equals("mce2e_client") || id.equals("mce2e120"))
                && logger.startsWith("dev.mce2e.bridge120.client.");
    }
}

final class ClientRuntime {
    static void logStartup(String milestone) {
        com.mojang.logging.LogUtils.getLogger().info("mc-e2e: {}", milestone);
    }
}
