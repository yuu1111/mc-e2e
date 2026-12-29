package dev.mce2e.legacy.server.mixin;

import dev.mce2e.legacy.server.TickFreeze;
import java.util.function.BooleanSupplier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.ForgeEventFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ForgeEventFactory.class, remap = false)
abstract class LevelTickEventMixin {
    // Cancelling ServerLevel.tick alone leaves both Forge callbacks outside the freeze boundary.
    @Inject(method = {"onPreLevelTick", "onPostLevelTick"}, at = @At("HEAD"), cancellable = true, require = 2)
    private static void mce2e$freeze(Level level, BooleanSupplier hasTime, CallbackInfo ci) {
        if (level instanceof ServerLevel serverLevel && TickFreeze.of(serverLevel.getServer()).paused()) {
            ci.cancel();
        }
    }
}
