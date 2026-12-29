package dev.mce2e.shared;

import net.minecraft.client.Minecraft;

public final class VisibleSection implements SectionVisibility {
    @Override
    public boolean ready(Minecraft game) {
        return game.levelRenderer.isSectionCompiledAndVisible(game.player.blockPosition(), 0L);
    }
}
