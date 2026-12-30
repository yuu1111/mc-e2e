package dev.mce2e.testmod.machine.v26_4_1_fabric;

import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class MachineRegistration {
    private MachineRegistration() {}

    private static BlockEntityType<MachineEntity> type;

    static BlockEntityType<MachineEntity> type() {
        return type;
    }

    public static void register(Identifier id, Block machine) {
        type = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id,
                FabricBlockEntityTypeBuilder.create(MachineEntity::new, machine).build());
        Registry.register(BuiltInRegistries.TEST_FUNCTION, id, helper -> MachineGameTest.run(helper, machine));
        MachineProtocol.register();
    }
}
