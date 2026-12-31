package dev.mce2e.v1_13_2.game.server.mixin;

import dev.mce2e.game.server.TickFreeze;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.WorldServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldServer.class)
abstract class ServerLevelMixin {
    @Unique
    private static boolean mce2e$paused(WorldServer level) {
        return TickFreeze.of(level.getServer()).paused();
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void mce2e$freeze(BooleanSupplier hasTime, CallbackInfo ci) {
        WorldServer level = (WorldServer) (Object) this;
        if (mce2e$paused(level)) {
            level.getChunkProvider().tick(hasTime);
            level.getPlayerChunkMap().tick();
            ci.cancel();
        }
    }

    @Inject(method = "tickEntities", at = @At("HEAD"), cancellable = true)
    private void mce2e$freezeEntities(CallbackInfo ci) {
        WorldServer level = (WorldServer) (Object) this;
        if (!mce2e$paused(level)) {
            return;
        }
        Set<Entity> roots = new LinkedHashSet<>();
        for (EntityPlayer player : level.playerEntities) {
            roots.add(player.getLowestRidingEntity());
        }
        for (Entity root : roots) {
            mce2e$tickRoot(level, root);
        }
        ci.cancel();
    }

    @Unique
    private static void mce2e$tickRoot(WorldServer level, Entity root) {
        if (!root.removed) {
            level.tickEntity(root);
        }
    }
}
