package dev.mce2e.testmod;

import dev.mce2e.protocol.GameEvents;
import java.util.Map;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

final class ProbeItem extends Item {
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
