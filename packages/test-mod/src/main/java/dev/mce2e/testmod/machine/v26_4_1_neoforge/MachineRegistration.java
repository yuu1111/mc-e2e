package dev.mce2e.testmod.machine.v26_4_1_neoforge;

import dev.mce2e.testmod.registry.TestModIds;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class MachineRegistration {
    private MachineRegistration() {}

    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, TestModIds.ID);
    private static final DeferredRegister<Consumer<GameTestHelper>> TESTS =
            DeferredRegister.create(Registries.TEST_FUNCTION, TestModIds.ID);
    private static Supplier<BlockEntityType<MachineEntity>> type;

    static BlockEntityType<MachineEntity> type() {
        return type.get();
    }

    public static void register(IEventBus bus, DeferredBlock<MachineBlock> machine) {
        type = ENTITIES.register("machine", () -> new BlockEntityType<>(MachineEntity::new, machine.get()));
        ENTITIES.register(bus);
        TESTS.register("machine", () -> helper -> MachineGameTest.run(helper, machine.get()));
        TESTS.register(bus);
        bus.addListener(MachineProtocol::register);
    }
}
