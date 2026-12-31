package dev.mce2e.v1_21_1.entrypoint.game.client.mixin;

class GuiDrawMixinMethods {
    @Inject(method = "blitSprite(Lnet/minecraft/resources/ResourceLocation;IIIII)V", at = @At("HEAD"))
    private void mce2e$sprite(ResourceLocation id, int x, int y, int z, int w, int h, CallbackInfo ci) {
        if (!DrawCapture.active()) {
            return;
        }
        Map<String, Object> entry = DrawCapture.add(mce2e$pose(), "sprite", x, y, w, h);
        if (entry != null) {
            entry.put("sprite", id.toString());
        }
    }
}
