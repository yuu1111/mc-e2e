package dev.mce2e.game.client.mixin.v1_15_2;

class GuiDrawMixinMethods {
    @Inject(method = "fill(Lcom/mojang/math/Matrix4f;IIIII)V", at = @At("HEAD"))
    private static void mce2e$fill(Matrix4f pose, int x, int y, int endX, int endY, int color, CallbackInfo ci);

    @Inject(method = "innerBlit(IIIIIFFFF)V", at = @At("HEAD"))
    private static void mce2e$texture(int x, int endX, int y, int endY, int z,
                                      float u0, float u1, float v0, float v1, CallbackInfo ci) {
        if (!DrawCapture.active()) {
            return;
        }
        Matrix4f pose = new Matrix4f();
        pose.setIdentity();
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
