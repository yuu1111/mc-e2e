package dev.mce2e.legacy.client.mixin;

import net.minecraft.client.gui.components.AbstractWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractWidget.class)
public interface WidgetAccess {
    @Accessor("isHovered") boolean mce2e$hovered();
}
