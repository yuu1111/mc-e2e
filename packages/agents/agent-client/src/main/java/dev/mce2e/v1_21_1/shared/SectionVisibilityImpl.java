package dev.mce2e.v1_21_1.shared;

import dev.mce2e.shared.SectionVisibility;
import net.minecraft.client.Minecraft;

public final class SectionVisibilityImpl implements SectionVisibility {
    @Override
    public boolean ready(Minecraft game) {
        return game.levelRenderer.isSectionCompiled(game.player.blockPosition());
    }
}
