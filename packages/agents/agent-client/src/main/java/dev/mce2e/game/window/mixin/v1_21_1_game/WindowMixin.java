package dev.mce2e.game.window.mixin.v1_21_1_game;

import com.mojang.blaze3d.platform.DisplayData;
import com.mojang.blaze3d.platform.Window;
import dev.mce2e.game.window.HiddenWindow;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Window.class)
abstract class WindowMixin {
    @Redirect(method = "<init>", at = @At(value = "FIELD",
            target = "Lcom/mojang/blaze3d/platform/DisplayData;isFullscreen:Z"))
    private boolean mce2e$windowed(DisplayData display) {
        return !HiddenWindow.requested() && display.isFullscreen;
    }

    @Redirect(method = "<init>", at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/glfw/GLFW;glfwDefaultWindowHints()V", remap = false))
    private void mce2e$hints() {
        GLFW.glfwDefaultWindowHints();
        if (HiddenWindow.requested()) {
            GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
            GLFW.glfwWindowHint(GLFW.GLFW_FOCUSED, GLFW.GLFW_FALSE);
            GLFW.glfwWindowHint(GLFW.GLFW_FOCUS_ON_SHOW, GLFW.GLFW_FALSE);
        }
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void mce2e$hide(CallbackInfo ci) {
        if (!HiddenWindow.requested()) {
            return;
        }
        long handle = ((Window) (Object) this).getWindow();
        GLFW.glfwHideWindow(handle);
        if (GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_VISIBLE) != GLFW.GLFW_FALSE) {
            throw new IllegalStateException("HEADLESS_FAILED: GLFW window is still visible");
        }
    }

    @Inject(method = "toggleFullScreen", at = @At("HEAD"), cancellable = true)
    private void mce2e$preventFullscreen(CallbackInfo ci) {
        if (HiddenWindow.requested()) {
            ci.cancel();
        }
    }
}
