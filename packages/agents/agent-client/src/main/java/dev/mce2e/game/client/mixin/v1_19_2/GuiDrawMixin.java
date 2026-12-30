package dev.mce2e.game.client.mixin.v1_19_2;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Matrix4f;
import dev.mce2e.game.client.DrawCapture;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiComponent;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiComponent.class)
abstract class GuiDrawMixin {
    @Inject(method = "innerFill", at = @At("HEAD"))
    private static void mce2e$fill(Matrix4f pose, int x, int y, int endX, int endY, int color, CallbackInfo ci) {
        Map<String, Object> entry = DrawCapture.add(pose, "rect", x, y, endX - x, endY - y);
        if (entry != null) {
            entry.put("color", color);
        }
    }

    @Inject(method = "innerBlit(Lcom/mojang/math/Matrix4f;IIIIIFFFF)V", at = @At("HEAD"))
    private static void mce2e$texture(Matrix4f pose, int x, int endX, int y, int endY, int z,
                                      float u0, float u1, float v0, float v1, CallbackInfo ci) {
        Map<String, Object> entry = DrawCapture.add(pose, "sprite", x, y, endX - x, endY - y);
        if (entry != null) {
            int id = RenderSystem.getShaderTexture(0);
            TextureAccess textures = (TextureAccess) Minecraft.getInstance().getTextureManager();
            for (Map.Entry<ResourceLocation, AbstractTexture> texture : textures.mce2e$byPath().entrySet()) {
                if (((TextureIdAccess) texture.getValue()).mce2e$id() == id) {
                    entry.put("sprite", texture.getKey().toString());
                    break;
                }
            }
        }
    }
}
