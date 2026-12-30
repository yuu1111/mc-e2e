package dev.mce2e.game.client.mixin.v1_21_1_game;

import net.minecraft.client.KeyboardHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(KeyboardHandler.class)
public interface KeyboardAccess {
    @Invoker("keyPress") void mce2e$keyPress(long window, int key, int scan, int action, int modifiers);
}
