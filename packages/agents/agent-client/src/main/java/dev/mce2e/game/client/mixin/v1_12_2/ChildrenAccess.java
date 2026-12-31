package dev.mce2e.game.client.mixin.v1_12_2;

import java.util.List;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiLabel;
import net.minecraft.client.gui.GuiScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GuiScreen.class)
public interface ChildrenAccess {
    @Accessor("buttonList") List<GuiButton> mce2e$buttons();
    @Accessor("labelList") List<GuiLabel> mce2e$labels();
}
