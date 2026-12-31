package dev.mce2e.v1_13_2.game.client.mixin;

import dev.mce2e.game.client.FrozenLevel;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ITickable;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(World.class)
abstract class LevelClockMixin {
    @Inject(method = "tickEntity(Lnet/minecraft/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
    private void mce2e$freezeEntity(Entity entity, CallbackInfo ci) {
        if (!(this instanceof FrozenLevel level) || !level.mce2e$paused() || entity instanceof EntityPlayer
                || entity.isBeingRidden() && entity.getRecursivePassengers().stream().anyMatch(EntityPlayer.class::isInstance)) {
            return;
        }
        entity.lastTickPosX = entity.prevPosX = entity.posX;
        entity.lastTickPosY = entity.prevPosY = entity.posY;
        entity.lastTickPosZ = entity.prevPosZ = entity.posZ;
        entity.prevRotationYaw = entity.rotationYaw;
        entity.prevRotationPitch = entity.rotationPitch;
        ci.cancel();
    }

    @Redirect(method = "tickEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/ITickable;tick()V"))
    private void mce2e$tickTileEntity(ITickable tile) {
        if (!(this instanceof FrozenLevel level) || !level.mce2e$paused()) {
            tile.tick();
        }
    }
}
