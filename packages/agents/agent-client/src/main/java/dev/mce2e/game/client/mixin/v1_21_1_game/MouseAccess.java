package dev.mce2e.game.client.mixin.v1_21_1_game;

import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(MouseHandler.class)
public interface MouseAccess {
    @Invoker("onMove") void mce2e$onMove(long window, double x, double y);
}
