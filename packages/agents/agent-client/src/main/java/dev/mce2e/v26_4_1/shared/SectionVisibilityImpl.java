package dev.mce2e.v26_4_1.shared;

import dev.mce2e.shared.SectionVisibility;
import net.minecraft.client.Minecraft;

public final class SectionVisibilityImpl implements SectionVisibility {
    @Override
    public boolean ready(Minecraft game) {
        return game.levelRenderer.isSectionCompiledAndVisible(game.player.blockPosition(), 0L);
    }
}
