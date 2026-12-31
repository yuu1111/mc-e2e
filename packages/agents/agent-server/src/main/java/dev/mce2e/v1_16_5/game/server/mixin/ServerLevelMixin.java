package dev.mce2e.v1_16_5.game.server.mixin;

import dev.mce2e.game.server.TickFreeze;
import java.util.function.BooleanSupplier;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
    @org.spongepowered.asm.mixin.Unique
    private static boolean mce2e$carriesPlayer(Entity entity) {
        return entity.getSelfAndPassengers().anyMatch(ServerPlayer.class::isInstance);
    }

    @org.spongepowered.asm.mixin.Unique
    private static Iterable<Entity> mce2e$entities(ServerLevel level) {
        return level.getAllEntities();
    }

    @org.spongepowered.asm.mixin.Unique
    private static void mce2e$tickCache(ServerChunkCache chunks, BooleanSupplier hasTime) {
        chunks.tick(hasTime);
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void mce2e$freeze(BooleanSupplier hasTime, CallbackInfo ci) {
        ServerLevel level = (ServerLevel) (Object) this;
        if (!TickFreeze.of(level.getServer()).paused()) {
            return;
        }
        ci.cancel();

        ServerChunkCache chunks = level.getChunkSource();
        mce2e$tickCache(chunks, hasTime);
        ChunkMapAccess map = (ChunkMapAccess) chunks.chunkMap;
        for (ChunkHolder holder : map.mce2e$chunks()) {
            LevelChunk chunk = holder.getTickingChunk();
            if (chunk != null) {
                holder.broadcastChanges(chunk);
            }
        }
        map.mce2e$trackEntities();
        for (Entity entity : mce2e$entities(level)) {
            if (entity.removed || entity.isPassenger()) {
                continue;
            }
            if (entity instanceof ServerPlayer || entity.isVehicle() && mce2e$carriesPlayer(entity)) {
                level.guardEntityTick(level::tickNonPassenger, entity);
            }
        }
    }
}
