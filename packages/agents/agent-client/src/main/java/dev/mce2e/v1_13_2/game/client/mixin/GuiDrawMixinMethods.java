package dev.mce2e.v1_13_2.game.client.mixin;

class GuiDrawMixinMethods {
    @Inject(method = "drawRect(IIIII)V", at = @At("HEAD"))
    private static void mce2e$fill(int x, int y, int endX, int endY, int color, CallbackInfo ci);

    @Inject(method = "drawTexturedModalRect(IIIIII)V", at = @At("HEAD"))
    private void mce2e$texture(int x, int y, int u, int v, int width, int height, CallbackInfo ci) {
        mce2e$sprite(x, y, width, height);
    }

    @Inject(method = "drawTexturedModalRect(FFIIII)V", at = @At("HEAD"))
    private void mce2e$textureAt(float x, float y, int u, int v, int width, int height, CallbackInfo ci) {
        mce2e$sprite(Math.round(x), Math.round(y), width, height);
    }

    @Inject(method = "drawModalRectWithCustomSizedTexture", at = @At("HEAD"))
    private static void mce2e$custom(int x, int y, float u, float v, int width, int height, float tw, float th, CallbackInfo ci) {
        mce2e$sprite(x, y, width, height);
    }

    @Inject(method = "drawScaledCustomSizeModalRect", at = @At("HEAD"))
    private static void mce2e$scaled(int x, int y, float u, float v, int sw, int sh, int width, int height,
                                     float tw, float th, CallbackInfo ci) {
        mce2e$sprite(x, y, width, height);
    }

    @org.spongepowered.asm.mixin.Unique
    private static void mce2e$sprite(int x, int y, int width, int height) {
        Map<String, Object> entry = DrawCapture.add("sprite", x, y, width, height);
        if (entry == null) {
            return;
        }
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
