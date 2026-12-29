package dev.mce2e.testmod;

import java.util.function.Function;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;

public final class TestMod implements ModInitializer {
    static final String ID = "mce2e_test";

    public static final class Client implements ClientModInitializer {
        @Override
        public void onInitializeClient() {
            if (LayerProbe.enabled()) {
                HudElementRegistry.addLast(LayerProbe.ID, LayerProbe::draw);
            }
        }
    }

    private static BlockEntityType<MachineEntity> machineType;

    static BlockEntityType<MachineEntity> machineType() {
        return machineType;
    }

    @Override
    public void onInitialize() {
        Identifier machineId = Identifier.fromNamespaceAndPath(ID, "machine");
        Block machine = registerBlock(machineId, MachineBlock::new);
        registerBlock(Identifier.fromNamespaceAndPath(ID, "console"), ConsoleBlock::new);
        ResourceKey<Item> probe = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(ID, "probe"));
        Registry.register(BuiltInRegistries.ITEM, probe, new ProbeItem(new Item.Properties().setId(probe)));
        machineType = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, machineId,
                FabricBlockEntityTypeBuilder.create(MachineEntity::new, machine).build());
        Registry.register(BuiltInRegistries.TEST_FUNCTION, machineId, helper -> MachineGameTest.run(helper, machine));
        MachineProtocol.register();
    }

    private static Block registerBlock(Identifier id, Function<BlockBehaviour.Properties, Block> factory) {
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, id);
        Block block = Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(BlockBehaviour.Properties.of().setId(key)));
        ResourceKey<Item> item = ResourceKey.create(Registries.ITEM, id);
        Registry.register(BuiltInRegistries.ITEM, item,
                new BlockItem(block, new Item.Properties().setId(item).useBlockDescriptionPrefix()));
        return block;
    }
}
