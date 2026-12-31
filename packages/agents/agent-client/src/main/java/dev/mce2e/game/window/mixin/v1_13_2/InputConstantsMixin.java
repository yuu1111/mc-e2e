package dev.mce2e.game.window.mixin.v1_13_2;

import dev.mce2e.game.window.HiddenWindow;
import net.minecraft.client.MouseHelper;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(MouseHelper.class)
abstract class InputConstantsMixin {
    @Redirect(method = {"grabMouse", "ungrabMouse"}, require = 2, at = @At(value = "INVOKE", remap = false,
            target = "Lorg/lwjgl/glfw/GLFW;glfwSetCursorPos(JDD)V"))
    private void mce2e$position(long handle, double x, double y) {
        if (!HiddenWindow.requested()) {
            GLFW.glfwSetCursorPos(handle, x, y);
        }
    }

    @Redirect(method = {"grabMouse", "ungrabMouse"}, require = 2, at = @At(value = "INVOKE", remap = false,
            target = "Lorg/lwjgl/glfw/GLFW;glfwSetInputMode(JII)V"))
    private void mce2e$cursorMode(long handle, int mode, int value) {
        if (!HiddenWindow.requested()) {
            GLFW.glfwSetInputMode(handle, mode, value);
        }
    }
}
