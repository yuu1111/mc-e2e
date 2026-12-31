package dev.mce2e.v1_14_4.game.client.mixin;

import net.minecraft.client.renderer.texture.TextureObject;

interface TextureAccessMethods {
    @Accessor("byPath") Map<ResourceLocation, TextureObject> mce2e$byPath();
}
