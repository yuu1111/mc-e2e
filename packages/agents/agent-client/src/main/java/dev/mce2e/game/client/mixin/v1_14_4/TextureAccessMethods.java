package dev.mce2e.game.client.mixin.v1_14_4;

import net.minecraft.client.renderer.texture.TextureObject;

interface TextureAccessMethods {
    @Accessor("byPath") Map<ResourceLocation, TextureObject> mce2e$byPath();
}
