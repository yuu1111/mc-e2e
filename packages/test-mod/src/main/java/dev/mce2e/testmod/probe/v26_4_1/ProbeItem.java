package dev.mce2e.testmod.probe.v26_4_1;

import dev.mce2e.protocol.GameEvents;
import dev.mce2e.testmod.registry.TestModIds;
import java.util.Map;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

public final class ProbeItem extends Item {
    public ProbeItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (!level.isClientSide()) {
            GameEvents.emit(TestModIds.ID + ":used", Map.of("item", TestModIds.ID + ":probe"));
        }
        return InteractionResult.SUCCESS;
    }
}
