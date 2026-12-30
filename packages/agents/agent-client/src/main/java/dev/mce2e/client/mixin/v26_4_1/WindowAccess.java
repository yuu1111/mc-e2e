package dev.mce2e.client.mixin.v26_4_1;

import com.mojang.blaze3d.platform.Window;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Window.class)
public interface WindowAccess {
    @Invoker("isWindowFullscreen") boolean mce2e$isWindowFullscreen();
    @Invoker("onResize") void mce2e$onResize(int width, int height);
    @Invoker("onFramebufferResize") void mce2e$onFramebufferResize(int width, int height);
}
