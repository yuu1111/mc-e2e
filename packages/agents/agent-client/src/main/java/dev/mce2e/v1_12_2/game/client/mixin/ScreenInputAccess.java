package dev.mce2e.v1_12_2.game.client.mixin;

import java.io.IOException;
import net.minecraft.client.gui.GuiScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(GuiScreen.class)
public interface ScreenInputAccess {
    @Invoker("keyTyped") void mce2e$keyTyped(char c, int code) throws IOException;
    @Invoker("mouseClicked") void mce2e$mouseClicked(int x, int y, int button) throws IOException;
    @Invoker("mouseReleased") void mce2e$mouseReleased(int x, int y, int button);
    @Invoker("mouseClickMove") void mce2e$mouseClickMove(int x, int y, int button, long elapsed);
}
