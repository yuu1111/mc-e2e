package dev.mce2e.game.server.mixin.v1_20_1;

import dev.mce2e.game.server.TickFreeze;
import java.util.function.BooleanSupplier;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.entity.EntityTickList;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
    @Shadow @Final private PersistentEntitySectionManager<Entity> entityManager;
    @Shadow @Final EntityTickList entityTickList;

    @Unique
    private static void mce2e$tickTickets(ServerChunkCache chunks, BooleanSupplier hasTime) {
        chunks.tick(hasTime, false);
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void mce2e$freeze(BooleanSupplier hasTime, CallbackInfo ci) {
        ServerLevel level = (ServerLevel) (Object) this;
        if (!TickFreeze.of(level.getServer()).paused()) {
            return;
        }
        ci.cancel();

        ServerChunkCache chunks = level.getChunkSource();
        mce2e$tickTickets(chunks, hasTime);
        ChunkMapAccess map = (ChunkMapAccess) chunks.chunkMap;
        for (ChunkHolder holder : map.mce2e$chunks()) {
            LevelChunk chunk = holder.getTickingChunk();
            if (chunk != null) {
                holder.broadcastChanges(chunk);
            }
        }
        map.mce2e$trackEntities();
        entityTickList.forEach(entity -> {
            if (entity.isRemoved() || entity.isPassenger()) {
                return;
            }
            if (entity instanceof ServerPlayer || entity.isVehicle()
                    && entity.getSelfAndPassengers().anyMatch(ServerPlayer.class::isInstance)) {
                level.guardEntityTick(level::tickNonPassenger, entity);
            }
        });
        entityManager.tick();
    }
}
