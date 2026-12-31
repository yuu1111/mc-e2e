package dev.mce2e.common.shared;

import net.minecraft.client.Minecraft;

public interface SectionVisibility {
    SectionVisibility INSTANCE = SectionVisibilityBinding.create();

    boolean ready(Minecraft game);
}
