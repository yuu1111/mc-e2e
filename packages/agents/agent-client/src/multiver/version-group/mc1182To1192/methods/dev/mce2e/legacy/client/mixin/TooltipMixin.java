package dev.mce2e.legacy.client.mixin;

class TooltipMixin {
    @Inject(method = "renderText", at = @At("HEAD"))
    private void mce2e$text(Font font, int x, int y, com.mojang.math.Matrix4f pose,
                            MultiBufferSource.BufferSource buffers, CallbackInfo ci);
}
