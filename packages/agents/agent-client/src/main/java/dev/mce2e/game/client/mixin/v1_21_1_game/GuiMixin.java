package dev.mce2e.game.client.mixin.v1_21_1_game;

import dev.mce2e.game.client.ScreenshotService;
import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
abstract class GuiMixin {
    @Inject(method = "renderVignette", at = @At("HEAD"), cancellable = true)
    private void mce2e$skipWorldTint(CallbackInfo ci) {
        if (ScreenshotService.replaying()) {
            ci.cancel();
        }
    }
}
