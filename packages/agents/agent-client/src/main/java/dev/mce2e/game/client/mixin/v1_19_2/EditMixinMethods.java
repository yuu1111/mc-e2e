package dev.mce2e.game.client.mixin.v1_19_2;

import com.mojang.blaze3d.vertex.PoseStack;

class EditMixinMethods {
    @Inject(method = "renderButton", at = @At("HEAD"))
    private void mce2e$edit(PoseStack gui, int x, int y, float delta, CallbackInfo ci) {
        if (!DrawCapture.active()) {
            return;
        }
        EditBox box = (EditBox) (Object) this;
        Map<String, Object> entry = DrawCapture.add(gui.last().pose(), "edit", box.x, box.y, box.getWidth(), box.getHeight());
        if (entry != null) {
            entry.put("focused", box.isFocused());
            entry.put("type", box.getClass().getName());
        }
    }
}
