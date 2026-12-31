package dev.mce2e.v1_18_2.gametest.game.server;

import net.minecraft.commands.synchronization.ArgumentTypes;
import net.minecraft.commands.synchronization.EmptyArgumentSerializer;
import net.minecraft.gametest.framework.TestClassNameArgument;
import net.minecraft.gametest.framework.TestFunctionArgument;

public final class TestArguments {
    private TestArguments() {}

    public static void register() {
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
