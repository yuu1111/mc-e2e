package dev.mce2e.client.mixin.v26_4_1;

import dev.mce2e.client.ui.RenderCapture;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EditBox.class)
abstract class EditRenderMixin {
    @Inject(method = "extractWidgetRenderState", at = @At("HEAD"))
    private void mce2e$edit(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        RenderCapture.edit(graphics, (EditBox) (Object) this);
    }
}
