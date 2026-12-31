package dev.mce2e.v1_12_2.game.client.mixin;

import java.util.List;
import net.minecraft.client.gui.GuiLabel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GuiLabel.class)
public interface GuiLabelAccess {
    @Accessor("labels") List<String> mce2e$lines();
    @Accessor("width") int mce2e$width();
    @Accessor("height") int mce2e$height();
}
