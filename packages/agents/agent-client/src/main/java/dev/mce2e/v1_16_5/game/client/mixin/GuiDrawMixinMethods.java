package dev.mce2e.v1_16_5.game.client.mixin;

import org.lwjgl.opengl.GL11;

class GuiDrawMixinMethods {
    @Inject(method = "innerBlit(Lcom/mojang/math/Matrix4f;IIIIIFFFF)V", at = @At("HEAD"))
    private static void mce2e$texture(Matrix4f pose, int x, int endX, int y, int endY, int z,
                                      float u0, float u1, float v0, float v1, CallbackInfo ci) {
        Map<String, Object> entry = DrawCapture.add(pose, "sprite", x, y, endX - x, endY - y);
        if (entry != null) {
            int id = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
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
