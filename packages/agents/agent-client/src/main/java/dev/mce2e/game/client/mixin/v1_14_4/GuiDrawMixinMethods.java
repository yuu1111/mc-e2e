package dev.mce2e.game.client.mixin.v1_14_4;

import net.minecraft.client.renderer.texture.TextureObject;

class GuiDrawMixinMethods {
    @Inject(method = "fill(IIIII)V", at = @At("HEAD"))
    private static void mce2e$fill(int x, int y, int endX, int endY, int color, CallbackInfo ci) {
        Map<String, Object> entry = DrawCapture.add("rect", x, y, endX - x, endY - y);
        if (entry != null) {
            entry.put("color", color);
        }
    }

    @Inject(method = "innerBlit(IIIIIFFFF)V", at = @At("HEAD"))
    private static void mce2e$texture(int x, int endX, int y, int endY, int z,
                                      float u0, float u1, float v0, float v1, CallbackInfo ci) {
        if (!DrawCapture.active()) {
            return;
        }
        Map<String, Object> entry = DrawCapture.add("sprite", x, y, endX - x, endY - y);
        if (entry != null) {
            int id = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            TextureAccess textures = (TextureAccess) Minecraft.getInstance().getTextureManager();
            for (Map.Entry<ResourceLocation, TextureObject> texture : textures.mce2e$byPath().entrySet()) {
                if (texture.getValue() instanceof TextureIdAccess access && access.mce2e$id() == id) {
                    entry.put("sprite", texture.getKey().toString());
                    break;
                }
            }
        }
    }
}
