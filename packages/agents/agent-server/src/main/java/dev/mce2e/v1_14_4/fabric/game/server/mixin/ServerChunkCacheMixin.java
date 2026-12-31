package dev.mce2e.v1_14_4.fabric.game.server.mixin;

import dev.mce2e.game.server.ChunkTicker;
import dev.mce2e.game.server.TickFreeze;
import net.minecraft.server.level.ServerChunkCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerChunkCache.class)
abstract class ServerChunkCacheMixin implements ChunkTicker {
    // The dedicated server omits ChunkSource.tick, so the override retains its original name.
    @org.spongepowered.asm.mixin.Shadow(aliases = "a")
    public abstract void tick(java.util.function.BooleanSupplier hasTime);

    @Override
    public void mce2e$tick(java.util.function.BooleanSupplier hasTime) {
        tick(hasTime);
    }

    @Inject(method = "tickChunks", at = @At("HEAD"), cancellable = true)
    private void mce2e$freezeChunks(CallbackInfo ci) {
        ServerChunkCache chunks = (ServerChunkCache) (Object) this;
        if (TickFreeze.of(chunks.getLevel().getServer()).paused()) {
            ci.cancel();
        }
    }
}
