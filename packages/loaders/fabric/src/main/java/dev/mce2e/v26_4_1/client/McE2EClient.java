package dev.mce2e.v26_4_1.client;

import java.util.HashMap;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;

public final class McE2EClient implements ClientModInitializer {
    public static final String MOD_ID = "mce2e";
    private static final ClientRuntime RUNTIME = new ClientRuntime();

    @Override
    public void onInitializeClient() {
        RUNTIME.initialize();
        ClientLifecycleEvents.CLIENT_STARTED.register(RUNTIME::start);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> RUNTIME.stop());
        ClientTickEvents.END_CLIENT_TICK.register(RUNTIME::tick);
        LevelRenderEvents.AFTER_OPAQUE_TERRAIN.register(context ->
                RUNTIME.afterOpaque(context.levelRenderer(), context.levelState()));
    }

    public static void beginFrame() {
        RUNTIME.beginFrame();
    }

    public static void afterLevel() {
        RUNTIME.afterLevel();
    }

    public static void endFrame() {
        RUNTIME.endFrame();
    }

    static String modVersion() {
        return FabricLoader.getInstance().getModContainer(MOD_ID)
                .map(container -> container.getMetadata().getVersion().getFriendlyString()).orElse("unknown");
    }

    static Predicate<String> modClasses(String mod) {
        if (mod.equals("mce2e_client")) {
            return logger -> logger.startsWith("dev.mce2e.client.");
        }
        if (mod.equals("mce2e_server")) {
            return logger -> logger.startsWith("dev.mce2e.server.");
        }
        Optional<ModContainer> container = FabricLoader.getInstance().getModContainer(mod);
        if (container.isEmpty()) {
            return logger -> false;
        }
        Pattern className = Pattern.compile("[a-zA-Z0-9_$]++(?:[.][a-zA-Z0-9_$]++)*+");
        HashMap<String, Boolean> matches = new HashMap<String, Boolean>();
        return logger -> logger.length() <= 1024 && matches.computeIfAbsent(logger, name ->
                className.matcher(name).matches()
                        && container.get().findPath(name.replace('.', '/') + ".class").isPresent());
    }
}
