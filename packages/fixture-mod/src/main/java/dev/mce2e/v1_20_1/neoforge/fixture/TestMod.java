package dev.mce2e.v1_20_1.neoforge.fixture;

import dev.mce2e.fixture.console.ConsoleBlock;
import dev.mce2e.game.server.BridgeTests;
import java.util.function.Supplier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

@Mod(TestMod.ID)
public final class TestMod {
    static final String ID = "mce2e_test";

    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = entities();
    static final Supplier<MachineBlock> MACHINE = BLOCKS.register("machine", () -> new MachineBlock(properties()));
    private static final Supplier<BlockEntityType<MachineEntity>> MACHINE_TYPE = ENTITIES.register("machine",
            () -> BlockEntityType.Builder.of(MachineEntity::new, MACHINE.get()).build(null));

    private static DeferredRegister<BlockEntityType<?>> entities() {
        return DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, ID);
    }

    private static BlockBehaviour.Properties properties() {
        return BlockBehaviour.Properties.of();
    }

    static BlockEntityType<MachineEntity> machineType() {
        return MACHINE_TYPE.get();
    }

    private static void registerTests() {
        MinecraftForge.EVENT_BUS.addListener((ServerStartedEvent event) -> BridgeTests.register(Mce2e_test.class));
    }

    public TestMod() {
        registerTests();
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        DeferredRegister<Item> items = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
        Supplier<ConsoleBlock> console = BLOCKS.register("console", () -> new ConsoleBlock(properties()));
        items.register("machine", () -> new BlockItem(MACHINE.get(), new Item.Properties()));
        items.register("console", () -> new BlockItem(console.get(), new Item.Properties()));
        items.register("probe", () -> new ProbeItem(new Item.Properties()));
        BLOCKS.register(bus);
        items.register(bus);
        ENTITIES.register(bus);
        MachineProtocol.register();
    }
}
