package dev.mce2e.game.client.mixin.v1_13_2;

class EditMixinMethods {
    @Inject(method = "drawTextField", at = @At("HEAD"))
    private void mce2e$edit(int x, int y, float delta, CallbackInfo ci) {
        EditBox box = (EditBox) (Object) this;
        if (!DrawCapture.active() || !box.getVisible()) {
            return;
        }
        EditAccess size = (EditAccess) box;
        Map<String, Object> entry = DrawCapture.add("edit", box.x, box.y, size.mce2e$width(), size.mce2e$height());
        if (entry != null) {
            entry.put("focused", box.isFocused());
            entry.put("type", box.getClass().getName());
        }
    }
}
