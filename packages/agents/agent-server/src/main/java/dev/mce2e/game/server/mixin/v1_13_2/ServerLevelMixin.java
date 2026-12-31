package dev.mce2e.game.server.mixin.v1_13_2;

import dev.mce2e.game.server.TickFreeze;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.WorldServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldServer.class)
abstract class ServerLevelMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void mce2e$freeze(BooleanSupplier hasTime, CallbackInfo ci) {
        WorldServer level = (WorldServer) (Object) this;
        if (TickFreeze.of(level.getServer()).paused()) {
            level.getChunkProvider().tick(hasTime);
            level.getPlayerChunkMap().tick();
            ci.cancel();
        }
    }

    @Inject(method = "tickEntities", at = @At("HEAD"), cancellable = true)
    private void mce2e$freezeEntities(CallbackInfo ci) {
        WorldServer level = (WorldServer) (Object) this;
        if (!TickFreeze.of(level.getServer()).paused()) {
            return;
        }
        Set<Entity> roots = new LinkedHashSet<>();
        for (EntityPlayer player : level.playerEntities) {
            roots.add(player.getLowestRidingEntity());
        }
        for (Entity root : roots) {
            if (!root.removed) {
                level.tickEntity(root);
            }
        }
        ci.cancel();
    }
}
