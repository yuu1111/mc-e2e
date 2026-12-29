package dev.mce2e.bridge120.server.mixin;

import dev.mce2e.bridge120.server.TickFreeze;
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
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
    @Shadow @Final private PersistentEntitySectionManager<Entity> entityManager;
    @Shadow @Final EntityTickList entityTickList;

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void mce2e$freeze(BooleanSupplier hasTime, CallbackInfo ci) {
        ServerLevel level = (ServerLevel) (Object) this;
        if (!TickFreeze.of(level.getServer()).paused()) {
            return;
        }
        ci.cancel();

        // Skipping the entire level also drops block updates and entity tracking for client actions.
        ServerChunkCache chunks = level.getChunkSource();
        chunks.tick(hasTime, false);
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
