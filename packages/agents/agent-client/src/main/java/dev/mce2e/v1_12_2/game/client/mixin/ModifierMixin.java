package dev.mce2e.v1_12_2.game.client.mixin;

import dev.mce2e.game.client.LwjglInput;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Keyboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(GuiScreen.class)
abstract class ModifierMixin {
    @Redirect(method = {"isCtrlKeyDown", "isShiftKeyDown", "isAltKeyDown"}, require = 8,
            at = @At(value = "INVOKE", remap = false, target = "Lorg/lwjgl/input/Keyboard;isKeyDown(I)Z"))
    private static boolean mce2e$modifier(int key) {
        return LwjglInput.isDown(key) || Keyboard.isKeyDown(key);
    }
}
