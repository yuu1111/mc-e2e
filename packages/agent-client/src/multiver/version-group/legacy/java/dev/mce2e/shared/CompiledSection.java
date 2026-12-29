package dev.mce2e.shared;

import net.minecraft.client.Minecraft;

public final class CompiledSection implements SectionVisibility {
    @Override
    public boolean ready(Minecraft game) {
        return game.levelRenderer.isSectionCompiled(game.player.blockPosition());
    }
}
