package dev.mce2e.v1_13_2.game.window.mixin;

class WindowMixinMethods {
    @Redirect(method = "<init>", at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/glfw/GLFW;glfwDefaultWindowHints()V", remap = false))
    private void mce2e$hints() {
        GLFW.glfwDefaultWindowHints();
        if (HiddenWindow.requested()) {
            GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
            GLFW.glfwWindowHint(GLFW.GLFW_FOCUSED, GLFW.GLFW_FALSE);
        }
    }
}
