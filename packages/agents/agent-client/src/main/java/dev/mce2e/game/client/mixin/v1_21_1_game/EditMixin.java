package dev.mce2e.game.client.mixin.v1_21_1_game;

import dev.mce2e.game.client.DrawCapture;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EditBox.class)
abstract class EditMixin {
    @Inject(method = "renderWidget", at = @At("HEAD"))
    private void mce2e$edit(GuiGraphics gui, int x, int y, float delta, CallbackInfo ci) {
        if (!DrawCapture.active()) {
            return;
        }
        EditBox box = (EditBox) (Object) this;
        Map<String, Object> entry = DrawCapture.add(gui.pose().last().pose(), "edit", box.getX(), box.getY(), box.getWidth(), box.getHeight());
        if (entry != null) {
            entry.put("focused", box.isFocused());
            entry.put("type", box.getClass().getName());
        }
    }
}
