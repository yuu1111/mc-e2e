package dev.mce2e.v1_12_2.game.server.mixin;

import net.minecraft.block.material.Material;
import org.spongepowered.asm.mixin.Unique;

class BreakMixinMethods {
    @Unique
    private static boolean mce2e$isAir(IBlockState state) {
        return state.getMaterial() == Material.AIR;
    }
}
