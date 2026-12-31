package dev.mce2e.v1_12_2.game.window.mixin;

import dev.mce2e.game.window.HiddenWindow;
import java.awt.Canvas;
import java.awt.Frame;
import net.minecraft.client.Minecraft;
import org.lwjgl.LWJGLException;
import org.lwjgl.opengl.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class WindowMixin {
    @Shadow private boolean fullscreen;
    @Unique private Frame mce2e$host;

    @Inject(method = "setInitialDisplayMode", at = @At("HEAD"))
    private void mce2e$windowed(CallbackInfo ci) {
        if (HiddenWindow.requested()) {
            fullscreen = false;
        }
    }

    @Inject(method = "createDisplay", at = @At("HEAD"))
    private void mce2e$attach(CallbackInfo ci) throws LWJGLException {
        if (!HiddenWindow.requested()) {
            return;
        }
        Minecraft game = (Minecraft) (Object) this;
        Canvas canvas = new Canvas();
        canvas.setIgnoreRepaint(true);
        canvas.setFocusable(false);
        canvas.setSize(game.displayWidth, game.displayHeight);
        mce2e$host = new Frame();
        mce2e$host.setUndecorated(true);
        mce2e$host.setFocusableWindowState(false);
        mce2e$host.add(canvas);
        mce2e$host.pack();
        Display.setParent(canvas);
    }

    @Inject(method = "createDisplay", at = @At("RETURN"))
    private void mce2e$check(CallbackInfo ci) {
        if (HiddenWindow.requested() && !HiddenWindow.hidden()) {
            throw new IllegalStateException("HEADLESS_FAILED: LWJGL display is not attached to a hidden canvas");
        }
    }

    @Inject(method = "toggleFullscreen", at = @At("HEAD"), cancellable = true)
    private void mce2e$preventFullscreen(CallbackInfo ci) {
        if (HiddenWindow.requested()) {
            ci.cancel();
        }
    }

    @Inject(method = "shutdownMinecraftApplet", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lorg/lwjgl/opengl/Display;destroy()V", remap = false))
    private void mce2e$detach(CallbackInfo ci) {
        if (mce2e$host != null) {
            mce2e$host.dispose();
            mce2e$host = null;
        }
    }
}
