package dev.mce2e.game.server.mixin.v1_21_1_game;

import dev.mce2e.game.server.ServerEventSink;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({LivingEntity.class, ServerPlayer.class})
abstract class DeathMixin {
    @Inject(method = "die", at = @At("RETURN"))
    private void mce2e$death(DamageSource source, CallbackInfo ci) {
        LivingEntity entity = (LivingEntity) (Object) this;
        if (entity.getCommandSenderWorld() instanceof ServerLevel && entity.isDeadOrDying()) {
            ServerEventSink.death(entity, source);
        }
    }
}
