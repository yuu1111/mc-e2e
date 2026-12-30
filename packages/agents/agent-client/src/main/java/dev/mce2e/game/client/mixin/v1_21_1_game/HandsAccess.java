package dev.mce2e.game.client.mixin.v1_21_1_game;

import net.minecraft.client.renderer.ItemInHandRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ItemInHandRenderer.class)
public interface HandsAccess {
    @Accessor("mainHandHeight") float mce2e$mainHandHeight();
    @Accessor("oMainHandHeight") float mce2e$oMainHandHeight();
    @Accessor("offHandHeight") float mce2e$offHandHeight();
    @Accessor("oOffHandHeight") float mce2e$oOffHandHeight();
}
