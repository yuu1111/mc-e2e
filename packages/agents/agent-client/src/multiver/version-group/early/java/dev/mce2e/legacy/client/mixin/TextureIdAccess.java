package dev.mce2e.legacy.client.mixin;

import net.minecraft.client.renderer.texture.AbstractTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractTexture.class)
public interface TextureIdAccess {
    @Accessor("id") int mce2e$id();
}
