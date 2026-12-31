package dev.mce2e.v1_12_2.game.window.mixin;

import dev.mce2e.game.window.HiddenWindow;
import net.minecraft.util.MouseHelper;
import org.lwjgl.input.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(MouseHelper.class)
abstract class InputConstantsMixin {
    @Redirect(method = {"grabMouseCursor", "ungrabMouseCursor"}, require = 2,
            at = @At(value = "INVOKE", remap = false, target = "Lorg/lwjgl/input/Mouse;setGrabbed(Z)V"))
    private void mce2e$cursorMode(boolean grabbed) {
        if (!HiddenWindow.requested()) {
            Mouse.setGrabbed(grabbed);
        }
    }

    @Redirect(method = "ungrabMouseCursor",
            at = @At(value = "INVOKE", remap = false, target = "Lorg/lwjgl/input/Mouse;setCursorPosition(II)V"))
    private void mce2e$position(int x, int y) {
        if (!HiddenWindow.requested()) {
            Mouse.setCursorPosition(x, y);
        }
    }
}
