package dev.mce2e.v1_21_1.glfw.game.client.mixin;

import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(MouseHandler.class)
public interface MouseAccess {
    @Invoker("onMove") void mce2e$onMove(long window, double x, double y);
}
