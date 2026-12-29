package dev.mce2e.legacy.fabric;

import net.minecraft.commands.synchronization.ArgumentTypes;
import net.minecraft.commands.synchronization.EmptyArgumentSerializer;

class FabricBridge {
    private static void registerArguments() {
        if (!ArgumentTypes.isTypeRegistered(TestFunctionArgument.testFunctionArgument())) {
            ArgumentTypes.register("test_argument", TestFunctionArgument.class,
                    new EmptyArgumentSerializer<>(TestFunctionArgument::testFunctionArgument));
        }
        if (!ArgumentTypes.isTypeRegistered(TestClassNameArgument.testClassName())) {
            ArgumentTypes.register("test_class", TestClassNameArgument.class,
                    new EmptyArgumentSerializer<>(TestClassNameArgument::testClassName));
        }
    }
}
