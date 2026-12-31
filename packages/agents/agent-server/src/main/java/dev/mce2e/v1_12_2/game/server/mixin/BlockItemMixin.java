package dev.mce2e.v1_12_2.game.server.mixin;

import dev.mce2e.game.server.ServerEventSink;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.ForgeHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = ForgeHooks.class, remap = false)
abstract class BlockItemMixin {
    @Redirect(method = "onPlaceItemIntoWorld", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/World;markAndNotifyBlock(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/world/chunk/Chunk;Lnet/minecraft/block/state/IBlockState;Lnet/minecraft/block/state/IBlockState;I)V"))
    private static void mce2e$placed(World world, BlockPos pos, Chunk chunk, IBlockState before, IBlockState after, int flags) {
        world.markAndNotifyBlock(pos, chunk, before, after, flags);
        if (!world.isRemote && before != after && !after.getBlock().isAir(after, world, pos)) {
            ServerEventSink.placed(pos, after);
        }
    }
}
