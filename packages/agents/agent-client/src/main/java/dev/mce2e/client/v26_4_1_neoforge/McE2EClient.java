package dev.mce2e.client.v26_4_1_neoforge;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.lifecycle.ClientStartedEvent;
import net.neoforged.neoforge.client.event.lifecycle.ClientStoppingEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforgespi.language.IModFileInfo;
import net.neoforged.neoforgespi.language.ModFileScanData.ClassData;

@Mod(value = McE2EClient.MOD_ID, dist = Dist.CLIENT)
public final class McE2EClient {
    public static final String MOD_ID = "mce2e_client";

    public McE2EClient(IEventBus modEventBus) {
        ClientRuntime runtime = new ClientRuntime();
        runtime.initialize();
        IEventBus bus = NeoForge.EVENT_BUS;
        bus.addListener((ClientStartedEvent event) -> runtime.start(event.getClient()));
        bus.addListener((ClientStoppingEvent event) -> runtime.stop());
        bus.addListener((ClientTickEvent.Post event) -> runtime.tick(Minecraft.getInstance()));
        bus.addListener((RenderFrameEvent.Pre event) -> runtime.beginFrame());
        bus.addListener((RenderLevelStageEvent.AfterOpaqueBlocks event) ->
                runtime.afterOpaque(event.getLevelRenderer(), event.getLevelRenderState()));
        bus.addListener((RenderLevelStageEvent.AfterLevel event) -> runtime.afterLevel());
        bus.addListener((RenderFrameEvent.Post event) -> runtime.endFrame());
    }

    static String modVersion() {
        return ModList.get().getModContainerById(MOD_ID).map(container -> container.getModInfo().getVersion().toString()).orElse("unknown");
    }

    static Predicate<String> modClasses(String mod) {
        IModFileInfo info = ModList.get().getModFileById(mod);
        if (info == null) {
            return logger -> false;
        }
        Set<String> classes = new HashSet<>();
        for (ClassData data : info.getFile().getScanResult().getClasses()) {
            classes.add(data.clazz().getClassName());
        }
        return classes::contains;
    }
}
