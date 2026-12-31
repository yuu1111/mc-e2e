package dev.mce2e.v1_13_2.game.client.mixin;

import net.minecraft.client.gui.GuiTextField;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GuiTextField.class)
public interface EditAccess {
    @Accessor("isEnabled") boolean mce2e$enabled();
    @Accessor("width") int mce2e$width();
    @Accessor("height") int mce2e$height();
}
