package dev.mce2e.v1_20_1.fabric.fixture;

import dev.mce2e.fixture.console.ConsoleBlock;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;

public final class TestMod implements ModInitializer {
    static final String ID = "mce2e_test";
    static final MachineBlock MACHINE = new MachineBlock(properties());
    private static BlockEntityType<MachineEntity> machineType;

    static BlockEntityType<MachineEntity> machineType() {
        return machineType;
    }

    private static BlockBehaviour.Properties properties() {
        return BlockBehaviour.Properties.of();
    }

    @Override
    public void onInitialize() {
        dev.mce2e.game.fabric.FabricTests.register("mce2e_test.machine", new Mce2e_test()::machine);
        registerBlock("machine", MACHINE);
        registerBlock("console", new ConsoleBlock(properties()));
        Registry.register(items(), new ResourceLocation(ID, "probe"), new ProbeItem(new Item.Properties()));
        machineType = Registry.register(entities(), new ResourceLocation(ID, "machine"),
                FabricBlockEntityTypeBuilder.create(MachineEntity::new, MACHINE).build());
        MachineProtocol.register();
    }

    private static void registerBlock(String name, Block block) {
        ResourceLocation id = new ResourceLocation(ID, name);
        Registry.register(blocks(), id, block);
        Registry.register(items(), id, new BlockItem(block, new Item.Properties()));
    }

    private static Registry<Block> blocks() { return BuiltInRegistries.BLOCK; }

    private static Registry<Item> items() { return BuiltInRegistries.ITEM; }

    private static Registry<BlockEntityType<?>> entities() { return BuiltInRegistries.BLOCK_ENTITY_TYPE; }
}
