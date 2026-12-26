package dev.mce2e.testmod;

import dev.mce2e.protocol.GameEvents;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(TestMod.ID)
public final class TestMod {
    static final String ID = "mce2e_test";

    public TestMod(IEventBus bus) {
        var blocks = DeferredRegister.createBlocks(ID);
        var items = DeferredRegister.createItems(ID);
        var console = blocks.registerBlock("console", ConsoleBlock::new);
        items.registerSimpleBlockItem(console);
        items.registerItem("probe", ProbeItem::new);
        blocks.register(bus);
        items.register(bus);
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
