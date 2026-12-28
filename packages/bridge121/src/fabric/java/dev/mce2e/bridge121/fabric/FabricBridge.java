package dev.mce2e.bridge121.fabric;

import dev.mce2e.bridge121.server.ServerBridge;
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
        FabricTests.register("mce2e121.sandfalls", new Mce2e121()::sandFalls);
        if (!ArgumentTypeInfos.isClassRecognized(TestFunctionArgument.class)) {
            ArgumentTypeRegistry.registerArgumentType(ResourceLocation.withDefaultNamespace("test_argument"),
                    TestFunctionArgument.class, SingletonArgumentInfo.contextFree(TestFunctionArgument::testFunctionArgument));
        }
        if (!ArgumentTypeInfos.isClassRecognized(TestClassNameArgument.class)) {
            ArgumentTypeRegistry.registerArgumentType(ResourceLocation.withDefaultNamespace("test_class"),
                    TestClassNameArgument.class, SingletonArgumentInfo.contextFree(TestClassNameArgument::testClassName));
        }
        ServerLifecycleEvents.SERVER_STARTED.register(ServerBridge::start);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> ServerBridge.stop());
    }
}
