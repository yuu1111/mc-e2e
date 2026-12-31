package dev.mce2e.game.server.mixin.v1_17_1_chunktick;

import dev.mce2e.game.server.TickFreeze;
import net.minecraft.server.level.ServerChunkCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerChunkCache.class)
abstract class ServerChunkCacheMixin {
    @Inject(method = "tickChunks", at = @At("HEAD"), cancellable = true)
    private void mce2e$freezeChunks(CallbackInfo ci) {
        ServerChunkCache chunks = (ServerChunkCache) (Object) this;
        if (TickFreeze.of(chunks.getLevel().getServer()).paused()) {
            ci.cancel();
        }
    }
}
