package dev.mce2e.game.client.mixin.v1_21_1_game;

import dev.mce2e.game.client.DrawCapture;
import dev.mce2e.game.client.ScreenshotService;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
abstract class ScreenMixin {
    @Inject(method = "renderWithTooltip", at = @At("HEAD"))
    private void mce2e$begin(CallbackInfo ci) {
        if (!ScreenshotService.replaying()) {
            DrawCapture.begin((Screen) (Object) this);
        }
    }
}
