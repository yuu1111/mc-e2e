package dev.mce2e.v1_12_2.game.server.mixin;

import dev.mce2e.game.server.TickFreeze;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.FMLCommonHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = FMLCommonHandler.class, remap = false)
abstract class LevelTickEventMixin {
    @Inject(method = {"onPreWorldTick", "onPostWorldTick"}, at = @At("HEAD"), cancellable = true, require = 2)
    private void mce2e$freeze(World world, CallbackInfo ci) {
        if (world instanceof WorldServer && TickFreeze.of(world.getMinecraftServer()).paused()) {
            ci.cancel();
        }
    }
}
