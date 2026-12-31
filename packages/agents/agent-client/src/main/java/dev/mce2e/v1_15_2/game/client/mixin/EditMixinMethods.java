package dev.mce2e.v1_15_2.game.client.mixin;

class EditMixinMethods {
    @Inject(method = "renderButton", at = @At("HEAD"))
    private void mce2e$edit(int x, int y, float delta, CallbackInfo ci) {
        if (!DrawCapture.active()) {
            return;
        }
        EditBox box = (EditBox) (Object) this;
        Map<String, Object> entry = DrawCapture.add(new PoseStack().last().pose(), "edit",
                box.x, box.y, box.getWidth(), ((WidgetAccess) box).mce2e$height());
        if (entry != null) {
            entry.put("focused", box.isFocused());
            entry.put("type", box.getClass().getName());
        }
    }
}
