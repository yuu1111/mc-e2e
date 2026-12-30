package dev.mce2e.testmod.v1_21_1_neoforge;

import dev.mce2e.testmod.console.ConsoleBlock;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(TestMod.ID)
public final class TestMod {
    static final String ID = "mce2e_test";

    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
    static final DeferredBlock<MachineBlock> MACHINE = BLOCKS.registerBlock("machine", MachineBlock::new);
    private static final Supplier<BlockEntityType<MachineEntity>> MACHINE_TYPE = ENTITIES.register("machine",
            () -> BlockEntityType.Builder.of(MachineEntity::new, MACHINE.get()).build(null));

    static BlockEntityType<MachineEntity> machineType() {
        return MACHINE_TYPE.get();
    }

    public TestMod(IEventBus bus) {
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) ->
                dev.mce2e.game.server.BridgeTests.register(Mce2e_test.class));
        DeferredRegister.Items items = DeferredRegister.createItems(ID);
        DeferredBlock<ConsoleBlock> console = BLOCKS.registerBlock("console", ConsoleBlock::new);
        items.registerSimpleBlockItem(MACHINE);
        items.registerSimpleBlockItem(console);
        items.registerItem("probe", ProbeItem::new);
        BLOCKS.register(bus);
        items.register(bus);
        ENTITIES.register(bus);
        bus.addListener(MachineProtocol::register);
    }
}
