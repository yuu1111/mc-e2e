package dev.mce2e.game.client.mixin.v1_19_2;

class TooltipMixinMethods {
    @Inject(method = "renderText", at = @At("HEAD"))
    private void mce2e$text(Font font, int x, int y, com.mojang.math.Matrix4f pose,
                            MultiBufferSource.BufferSource buffers, CallbackInfo ci);
}
