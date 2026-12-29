package dev.mce2e.bridge120.fabric;

import dev.mce2e.bridge120.Mce2e120;
import dev.mce2e.bridge120.server.ServerBridge;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.ArgumentTypeRegistry;
import net.minecraft.commands.synchronization.ArgumentTypeInfos;
import net.minecraft.commands.synchronization.SingletonArgumentInfo;
import net.minecraft.gametest.framework.TestClassNameArgument;
import net.minecraft.gametest.framework.TestFunctionArgument;
import net.minecraft.resources.ResourceLocation;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

public final class FabricBridge implements ModInitializer {
    @Override
    public void onInitialize() {
        FabricTests.register("mce2e120.sandfalls", new Mce2e120()::sandFalls);
        if (!ArgumentTypeInfos.isClassRecognized(TestFunctionArgument.class)) {
            ArgumentTypeRegistry.registerArgumentType(new ResourceLocation("test_argument"),
                    TestFunctionArgument.class, SingletonArgumentInfo.contextFree(TestFunctionArgument::testFunctionArgument));
        }
        if (!ArgumentTypeInfos.isClassRecognized(TestClassNameArgument.class)) {
            ArgumentTypeRegistry.registerArgumentType(new ResourceLocation("test_class"),
                    TestClassNameArgument.class, SingletonArgumentInfo.contextFree(TestClassNameArgument::testClassName));
        }
        // The release bundle omits the GameTest module that advances tests in Loom.
        if (!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("fabric-gametest-api-v1")) {
            net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(server -> {
                if (!net.minecraft.SharedConstants.IS_RUNNING_IN_IDE) {
                    net.minecraft.gametest.framework.GameTestTicker.SINGLETON.tick();
                }
            });
        }
        ServerLifecycleEvents.SERVER_STARTED.register(ServerBridge::start);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> ServerBridge.stop());
    }
}
