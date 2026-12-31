package dev.mce2e.game.client.mixin.v1_13_2;

import java.util.List;
import net.minecraft.client.gui.GuiEventHandler;
import net.minecraft.client.gui.IGuiEventListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(GuiEventHandler.class)
public interface ChildrenAccess {
    @Invoker("getChildren") List<? extends IGuiEventListener> mce2e$children();
}
