package dev.mce2e.v1_19_2.game.client.mixin;

class TooltipMixinMethods {
    @Inject(method = "renderText", at = @At("HEAD"))
    private void mce2e$text(Font font, int x, int y, com.mojang.math.Matrix4f pose,
                            MultiBufferSource.BufferSource buffers, CallbackInfo ci);
}
