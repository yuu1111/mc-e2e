package dev.mce2e.game.client.mixin.v1_19_2;

import net.minecraft.client.renderer.texture.AbstractTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractTexture.class)
public interface TextureIdAccess {
    @Accessor("id") int mce2e$id();
}
