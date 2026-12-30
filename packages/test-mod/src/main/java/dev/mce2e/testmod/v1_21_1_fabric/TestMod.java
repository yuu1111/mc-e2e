package dev.mce2e.testmod.v1_21_1_fabric;

import dev.mce2e.testmod.console.ConsoleBlock;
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
    static final MachineBlock MACHINE = new MachineBlock(BlockBehaviour.Properties.of());
    private static BlockEntityType<MachineEntity> machineType;

    static BlockEntityType<MachineEntity> machineType() {
        return machineType;
    }

    @Override
    public void onInitialize() {
        dev.mce2e.game.fabric.FabricTests.register("mce2e_test.machine", new Mce2e_test()::machine);
        registerBlock("machine", MACHINE);
        registerBlock("console", new ConsoleBlock(BlockBehaviour.Properties.of()));
        Registry.register(BuiltInRegistries.ITEM, ResourceLocation.fromNamespaceAndPath(ID, "probe"),
                new ProbeItem(new Item.Properties()));
        machineType = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(ID, "machine"),
                FabricBlockEntityTypeBuilder.create(MachineEntity::new, MACHINE).build());
        MachineProtocol.register();
    }

    private static void registerBlock(String name, Block block) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(ID, name);
        Registry.register(BuiltInRegistries.BLOCK, id, block);
        Registry.register(BuiltInRegistries.ITEM, id, new BlockItem(block, new Item.Properties()));
    }
}
