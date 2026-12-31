package dev.mce2e.game.server.mixin.v1_12_2;

import net.minecraft.block.material.Material;
import org.spongepowered.asm.mixin.Unique;

class BreakMixinMethods {
    @Unique
    private static boolean mce2e$isAir(IBlockState state) {
        return state.getMaterial() == Material.AIR;
    }
}
