package dev.mce2e.v26_4_1.client.mixin;

import dev.mce2e.client.ui.RenderCapture;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.gui.GuiSpriteScaling;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiGraphicsExtractor.class)
abstract class SpriteNameMixin {
    @Inject(method = "blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;IIIII)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;atlasLocation()Lnet/minecraft/resources/Identifier;"))
    private void mce2e$sprite(GuiPipeline pipeline, TextureAtlasSprite sprite, int x, int y, int w, int h,
                              int color, CallbackInfo ci) {
        RenderCapture.sprite(sprite.contents().name());
    }

    @Inject(method = "blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;IIIIIIIII)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;atlasLocation()Lnet/minecraft/resources/Identifier;"))
    private void mce2e$part(GuiPipeline pipeline, TextureAtlasSprite sprite, int sw, int sh, int u, int v,
                            int x, int y, int w, int h, int color, CallbackInfo ci) {
        RenderCapture.sprite(sprite.contents().name());
    }

    @Inject(method = "blitNineSliceInnerSegment",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;atlasLocation()Lnet/minecraft/resources/Identifier;"))
    private void mce2e$segment(GuiPipeline pipeline, GuiSpriteScaling.NineSlice scaling, TextureAtlasSprite sprite,
                               int x, int y, int w, int h, int u, int v, int tw, int th, int sw, int sh,
                               int color, CallbackInfo ci) {
        RenderCapture.sprite(sprite.contents().name());
    }

    @Inject(method = "blitTiledSprite",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;atlasLocation()Lnet/minecraft/resources/Identifier;"))
    private void mce2e$tile(GuiPipeline pipeline, TextureAtlasSprite sprite, int x, int y, int w, int h,
                            int u, int v, int tw, int th, int sw, int sh, int color, CallbackInfo ci) {
        RenderCapture.sprite(sprite.contents().name());
    }

    @Inject(method = "innerBlit(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIIIFFFFI)V",
            at = @At("HEAD"))
    private void mce2e$texture(GuiPipeline pipeline, Identifier texture, int x0, int x1, int y0, int y1,
                               float u0, float u1, float v0, float v1, int color, CallbackInfo ci) {
        RenderCapture.sprite(texture);
    }
}
