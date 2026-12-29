package dev.mce2e.testmod;

import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RegisterHudLayersEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(TestMod.ID)
public final class TestMod {
    static final String ID = "mce2e_test";

    @EventBusSubscriber(modid = ID, value = Dist.CLIENT)
    public static final class Client {
        @SubscribeEvent
        public static void register(RegisterHudLayersEvent event) {
            if (LayerProbe.enabled()) {
                event.registerAboveAll(LayerProbe.ID, LayerProbe::draw);
            }
        }
    }

    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
    private static final DeferredRegister<Consumer<GameTestHelper>> TESTS = DeferredRegister.create(Registries.TEST_FUNCTION, ID);
    private static final DeferredBlock<MachineBlock> MACHINE = BLOCKS.registerBlock("machine", MachineBlock::new);
    private static final Supplier<BlockEntityType<MachineEntity>> MACHINE_TYPE = ENTITIES.register("machine",
            () -> new BlockEntityType<>(MachineEntity::new, MACHINE.get()));

    static BlockEntityType<MachineEntity> machineType() {
        return MACHINE_TYPE.get();
    }

    public TestMod(IEventBus bus) {
        DeferredRegister.Items items = DeferredRegister.createItems(ID);
        DeferredBlock<ConsoleBlock> console = BLOCKS.registerBlock("console", ConsoleBlock::new);
        items.registerSimpleBlockItem(MACHINE);
        items.registerSimpleBlockItem(console);
        items.registerItem("probe", ProbeItem::new);
        BLOCKS.register(bus);
        items.register(bus);
        ENTITIES.register(bus);
        TESTS.register("machine", () -> helper -> MachineGameTest.run(helper, MACHINE.get()));
        TESTS.register(bus);
        bus.addListener(MachineProtocol::register);
    }
}
