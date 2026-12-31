package dev.mce2e.game.client.mixin.v1_11_2;

class EditMixinMethods {
    @Inject(method = "drawTextBox", at = @At("HEAD"))
    private void mce2e$edit(CallbackInfo ci) {
        EditBox box = (EditBox) (Object) this;
        if (!DrawCapture.active() || !box.getVisible()) {
            return;
        }
        EditAccess size = (EditAccess) box;
        Map<String, Object> entry = DrawCapture.add("edit", box.xPosition, box.yPosition, size.mce2e$width(), size.mce2e$height());
        if (entry != null) {
            entry.put("focused", box.isFocused());
            entry.put("type", box.getClass().getName());
        }
    }
}
