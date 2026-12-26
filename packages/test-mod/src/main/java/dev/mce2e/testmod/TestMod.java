package dev.mce2e.testmod;

import dev.mce2e.protocol.GameEvents;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(TestMod.ID)
public final class TestMod {
    static final String ID = "mce2e_test";

    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
    private static final DeferredRegister<Consumer<GameTestHelper>> TESTS = DeferredRegister.create(Registries.TEST_FUNCTION, ID);
    private static final DeferredBlock<MachineBlock> MACHINE = BLOCKS.registerBlock("machine", MachineBlock::new);
    static final Supplier<BlockEntityType<MachineEntity>> MACHINE_TYPE = ENTITIES.register("machine",
            () -> new BlockEntityType<>(MachineEntity::new, MACHINE.get()));

    public TestMod(IEventBus bus) {
        var items = DeferredRegister.createItems(ID);
        var console = BLOCKS.registerBlock("console", ConsoleBlock::new);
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

    private static final class MachineBlock extends BaseEntityBlock {
        MachineBlock(Properties properties) {
            super(properties);
        }

        @Override
        public MachineEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new MachineEntity(pos, state);
        }

        @Override
        public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                     BlockEntityType<T> type) {
            return level.isClientSide() ? null : createTickerHelper(type, MACHINE_TYPE.get(),
                    (world, pos, block, machine) -> machine.tick());
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                   Player player, BlockHitResult hit) {
            if (level.isClientSide()) MachineScreen.open(pos);
            return InteractionResult.SUCCESS;
        }
    }

    private static final class ConsoleBlock extends Block {
        ConsoleBlock(Properties properties) {
            super(properties);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                   Player player, BlockHitResult hit) {
            if (level.isClientSide()) ConsoleScreen.open();
            return InteractionResult.SUCCESS;
        }
    }

    private static final class ProbeItem extends Item {
        ProbeItem(Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResult use(Level level, Player player, InteractionHand hand) {
            if (!level.isClientSide()) {
                GameEvents.emit("mce2e_test:used", Map.of("item", "mce2e_test:probe"));
            }
            return InteractionResult.SUCCESS;
        }
    }
}
