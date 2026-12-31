package dev.mce2e.game.client.mixin.v1_12_2;

import dev.mce2e.game.client.TextFields;

class EditMixinMethods {
    @Inject(method = "drawTextBox", at = @At("HEAD"))
    private void mce2e$edit(CallbackInfo ci);

    @Inject(method = "drawTextBox", at = @At("RETURN"))
    private void mce2e$register(CallbackInfo ci) {
        EditBox box = (EditBox) (Object) this;
        if (DrawCapture.active() && box.getVisible()) {
            TextFields.record(box);
        }
    }
}
