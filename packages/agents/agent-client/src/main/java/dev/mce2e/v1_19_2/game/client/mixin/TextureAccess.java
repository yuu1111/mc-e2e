package dev.mce2e.v1_19_2.game.client.mixin;

import java.util.Map;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.renderer.texture.TextureManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(TextureManager.class)
public interface TextureAccess {
    @Accessor("byPath") Map<ResourceLocation, AbstractTexture> mce2e$byPath();
}
