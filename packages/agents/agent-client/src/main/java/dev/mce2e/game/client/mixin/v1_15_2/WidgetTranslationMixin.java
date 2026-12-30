package dev.mce2e.game.client.mixin.v1_15_2;

import dev.mce2e.game.client.WidgetTranslations;
import net.minecraft.client.resources.language.I18n;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(I18n.class)
abstract class WidgetTranslationMixin {
    @Inject(method = "get", at = @At("RETURN"))
    private static void mce2e$translated(String key, Object[] args, CallbackInfoReturnable<String> cir) {
        if (args.length == 0) {
            WidgetTranslations.remember(cir.getReturnValue(), key);
        }
    }
}
